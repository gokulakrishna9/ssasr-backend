import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative } from 'node:path';
import { describe, expect, it } from 'vitest';
import { CLAIM_ALLOW_LIST } from './claims.allowList';

/**
 * Claim control (content-gaps Req 12.1, 12.2): visitor-facing text in src/data and src/pages may use a
 * Claim_List term only where CLAIM_ALLOW_LIST records why. "Visitor-facing text" is string literals and
 * JSX text, with comments removed and id-like tokens (lowercase, no spaces: ids, paths, enum values) skipped.
 */

const SRC = join(process.cwd(), 'src');

/** Claim_List term -> pattern for its word forms. */
export const CLAIM_TERMS: Record<string, RegExp> = {
  diagnostic: /\bdiagnos\w*/gi,
  clinical: /\bclinical\w*/gi,
  commercial: /\bcommercial\w*/gi,
  validated: /\bvalidated\b/gi,
  patent: /\bpatent\w*/gi,
  breakthrough: /\bbreakthrough\w*/gi,
  revolutionary: /\brevolution\w*/gi,
  'AI-powered': /\bAI-powered\b/gi,
  'non-invasive': /\bnon-?invasive\b/gi,
  'early detection': /\bearly detection\b/gi,
  'investor return': /\binvestor returns?\b/gi,
  guaranteed: /\bguarantee\w*/gi,
};

function walk(dir: string): string[] {
  return readdirSync(dir).flatMap((name) => {
    const full = join(dir, name);
    return statSync(full).isDirectory() ? walk(full) : [full];
  });
}

/** String literals and JSX text of a source file, without comments. */
export function visitorText(source: string): string[] {
  const noComments = source.replace(/\/\*[\s\S]*?\*\//g, ' ').replace(/(^|[^:"'`\\])\/\/.*$/gm, '$1');
  const chunks: string[] = [];
  const pattern = /"((?:[^"\\\n]|\\.)*)"|'((?:[^'\\\n]|\\.)*)'|`((?:[^`\\]|\\.)*)`|>\s*([A-Za-z][^<>{}]*)</g;
  for (const m of noComments.matchAll(pattern)) {
    const text = m[1] ?? m[2] ?? m[3] ?? m[4] ?? '';
    if (/^[a-z0-9./_-]*$/.test(text)) continue; // ids, paths, enum values
    if (m[4] !== undefined && /===|=>|&&|\|\||;|\breturn\b/.test(text)) continue; // code between > and <, not JSX text
    chunks.push(text);
  }
  return chunks;
}

const files = ['data', 'pages']
  .flatMap((d) => walk(join(SRC, d)))
  .filter((f) => /\.tsx?$/.test(f) && !/\.test\.tsx?$/.test(f));

const found: Record<string, Record<string, string[]>> = {};
for (const file of files) {
  const rel = relative(SRC, file).replace(/\\/g, '/');
  for (const text of visitorText(readFileSync(file, 'utf8'))) {
    for (const [term, rx] of Object.entries(CLAIM_TERMS)) {
      if (text.match(rx)) ((found[rel] ??= {})[term] ??= []).push(text.slice(0, 120));
    }
  }
}

describe('claim control', () => {
  it('uses Claim_List terms in visitor text only where the allow-list records a reason', () => {
    const problems = Object.entries(found).flatMap(([file, terms]) =>
      Object.entries(terms)
        .filter(([term]) => !CLAIM_ALLOW_LIST[file]?.[term]?.trim())
        .map(([term, texts]) => `${file}: "${term}" in "${texts[0]}"`),
    );
    expect(problems).toEqual([]);
  });

  it('has no stale allow-list entries', () => {
    const stale = Object.entries(CLAIM_ALLOW_LIST).flatMap(([file, terms]) =>
      Object.keys(terms).filter((term) => !found[file]?.[term]).map((term) => `${file}: ${term}`),
    );
    expect(stale).toEqual([]);
  });

  it('recognises claim terms in strings and JSX text but not in identifiers or comments', () => {
    const sample = [
      'const patentOffice = p.type === "patent"; // a clinical comment',
      'const t = "A breakthrough result";',
      '<Typography>Fully non-invasive (UPE)</Typography>',
      'items.filter((p) => p.type === "clinical").map((x) => <Item key={x} />)',
    ].join('\n');
    const text = visitorText(sample).join(' | ');
    expect(text).toContain('A breakthrough result');
    expect(text).toContain('Fully non-invasive (UPE)');
    expect(text).not.toMatch(/clinical|patent/i);
  });
});
