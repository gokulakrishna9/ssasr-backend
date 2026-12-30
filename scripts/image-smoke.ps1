<#
.SYNOPSIS
  Image smoke test (spec ssasr-single-image-and-layout, Requirement 18.13). Builds a throwaway image from this folder,
  starts it with MySQL, checks the site, and removes everything it created. Runs on request, not in mvn verify.

.EXAMPLE
  powershell -File scripts\image-smoke.ps1
  powershell -File scripts\image-smoke.ps1 -ExtraCa C:\certs\proxy-root.pem   # behind a proxy that re-signs HTTPS
#>
param(
  [string]$ExtraCa = '',
  [int]$Port = 8093
)
$ErrorActionPreference = 'Continue'
$root = Split-Path -Parent $PSScriptRoot
$id = -join ((97..122) | Get-Random -Count 8 | ForEach-Object { [char]$_ })
$image = "ssasr-smoke:$id"; $net = "ssasr-smoke-$id"; $db = "ssasr-smoke-db-$id"; $app = "ssasr-smoke-app-$id"
function Rand([int]$n) { -join ((48..57 + 65..90 + 97..122) | Get-Random -Count $n | ForEach-Object { [char]$_ }) }
$dbPw = Rand 24; $rootPw = Rand 24; $jwt = Rand 48
$results = New-Object System.Collections.ArrayList
function Check([string]$name, [bool]$ok, [string]$detail) {
  [void]$results.Add([pscustomobject]@{ Ok = $(if ($ok) { 'PASS' } else { 'FAIL' }); Check = $name; Detail = $detail })
}
function Get-Url([string]$path) {
  $file = [IO.Path]::GetTempFileName()
  $status = curl.exe -s -o $file -w '%{http_code}' --max-time 20 "http://127.0.0.1:$Port$path"
  $body = [IO.File]::ReadAllText($file); Remove-Item $file
  [pscustomobject]@{ Status = [int]$status; Body = $body }
}

try {
  Write-Host "Building $image (this takes a few minutes the first time)..."
  $buildArgs = @('build', '-t', $image)
  if ($ExtraCa) { $buildArgs += @('--secret', "id=extra_ca,src=$ExtraCa") }
  $buildArgs += $root
  & docker @buildArgs *> (Join-Path $env:TEMP "image-smoke-$id.log")
  Check 'image builds' ($LASTEXITCODE -eq 0) "log: %TEMP%\image-smoke-$id.log"
  if ($LASTEXITCODE -ne 0) { throw 'build failed' }

  # The run stage holds only the JRE, the jar and the website files, and runs as a non-root user.
  $inside = docker run --rm --entrypoint sh $image -c 'id -u; command -v node npm || echo no-node; ls /app; ls /app/web | head -5; test -d /app/web/node_modules && echo has-node-modules || echo no-node-modules' 2>&1
  $text = ($inside -join "`n")
  Check 'runs as a non-root user' (($inside | Select-Object -First 1) -eq '10001') "uid $($inside | Select-Object -First 1)"
  Check 'no Node, npm or node_modules in the run stage' ($text -match 'no-node' -and $text -match 'no-node-modules' -and $text -notmatch '/node\b') ''
  Check 'website files at /app/web' ($text -match 'index\.html' -and $text -match 'assets') ''

  docker network create $net 2>&1 | Out-Null
  docker run -d --name $db --network $net -e MYSQL_DATABASE=ssasr -e MYSQL_USER=ssasr -e "MYSQL_PASSWORD=$dbPw" -e "MYSQL_ROOT_PASSWORD=$rootPw" mysql:8.4 --character-set-server=utf8mb4 --collation-server=utf8mb4_0900_ai_ci 2>&1 | Out-Null
  for ($i = 0; $i -lt 60; $i++) { Start-Sleep 3; docker exec -e "MYSQL_PWD=$dbPw" $db mysql -ussasr -h 127.0.0.1 -e 'select 1' ssasr 2>&1 | Out-Null; if ($LASTEXITCODE -eq 0) { break } }
  docker run -d --name $app --network $net -p "127.0.0.1:${Port}:8080" `
    -e "SSASR_DB_R2DBC_URL=r2dbc:mysql://${db}:3306/ssasr?sslMode=disabled&allowPublicKeyRetrieval=true" `
    -e "SSASR_DB_JDBC_URL=jdbc:mysql://${db}:3306/ssasr?allowPublicKeyRetrieval=true&useSSL=false" `
    -e SSASR_DB_USER=ssasr -e "SSASR_DB_PASSWORD=$dbPw" -e "SSASR_JWT_SECRET=$jwt" -e SSASR_SEED=true $image 2>&1 | Out-Null
  $up = $false
  for ($i = 0; $i -lt 60; $i++) { Start-Sleep 3; if ((Get-Url '/actuator/health/liveness').Status -eq 200) { $up = $true; break } }
  Check 'the container starts (prod profile)' $up ''
  if (-not $up) { throw 'not started' }

  $front = Get-Url '/'
  Check '/ is the website' ($front.Status -eq 200 -and $front.Body -match '<div id="root">' -and $front.Body -notmatch '__CSP_NONCE__') "status $($front.Status)"
  $deep = Get-Url '/biophoton/about/history'
  Check 'a deep link gets the website' ($deep.Status -eq 200 -and $deep.Body -match '<div id="root">') "status $($deep.Status)"
  $asset = [regex]::Match($front.Body, 'src="(/assets/[^"]+\.js)"').Groups[1].Value
  $a = if ($asset) { Get-Url $asset } else { [pscustomobject]@{ Status = 0; Body = '' } }
  Check 'a hashed asset is served' ($a.Status -eq 200 -and $a.Body.Length -gt 1000) "$asset -> $($a.Status)"
  for ($i = 0; $i -lt 20; $i++) { if ((docker logs $app 2>&1 | Select-String 'Seed finished' -Quiet)) { break }; Start-Sleep 2 }
  $nav = Get-Url '/api/v1/navigation'
  Check '/api/v1/navigation answers' ($nav.Status -eq 200) "status $($nav.Status)"
  Check '/healthz answers' ((Get-Url '/healthz').Status -eq 200) ''
  Check '/actuator/health/liveness answers' ((Get-Url '/actuator/health/liveness').Status -eq 200) ''
  $logs = (docker logs $app 2>&1) -join "`n"
  Check 'no secret in the logs' (-not ($logs.Contains($dbPw) -or $logs.Contains($jwt) -or $logs.Contains($rootPw))) ''
} catch {
  Check 'smoke test ran to the end' $false $_.Exception.Message
} finally {
  docker rm -f $app $db 2>&1 | Out-Null
  docker network rm $net 2>&1 | Out-Null
  docker image rm -f $image 2>&1 | Out-Null
  $results | Format-Table -AutoSize | Out-String -Width 200 | Write-Host
  $failed = @($results | Where-Object { $_.Ok -eq 'FAIL' }).Count
  if ($failed) { Write-Host "Image smoke test FAILED ($failed)"; exit 1 } else { Write-Host 'Image smoke test passed.' }
}
