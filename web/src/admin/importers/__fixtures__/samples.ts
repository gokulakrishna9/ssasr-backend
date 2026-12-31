import JSZip from 'jszip';

/**
 * Small Excel and Word files for the importer tests (layout spec, Requirements 18.9 and 18.10), built from readable
 * XML so that what each sample holds is visible here, not hidden in a binary file.
 */

const MAIN = 'http://schemas.openxmlformats.org/spreadsheetml/2006/main';
const REL = 'http://schemas.openxmlformats.org/officeDocument/2006/relationships';
const PKG_REL = 'http://schemas.openxmlformats.org/package/2006/relationships';
const XML = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>';

async function zip(files: Record<string, string | Uint8Array>): Promise<ArrayBuffer> {
  const z = new JSZip();
  for (const [name, content] of Object.entries(files)) z.file(name, content);
  return z.generateAsync({ type: 'arraybuffer' });
}

export async function asFile(bytes: ArrayBuffer, name: string, type: string): Promise<File> {
  return new File([bytes], name, { type });
}

// ---- Excel ----

/** A cell: `s` shared string index, `n` number, `d` date serial (style 1), `b` boolean, `f` formula with its stored value. */
type XCell = { s: number } | { n: number } | { d: number } | { b: boolean } | { f: string; v: number } | null;

function sheetXml(rows: XCell[][], merges: string[] = []): string {
  const col = (i: number) => String.fromCharCode(65 + i);
  const cells = rows
    .map((r, ri) => {
      const cs = r
        .map((c, ci) => {
          const ref = `${col(ci)}${ri + 1}`;
          if (c === null) return '';
          if ('s' in c) return `<c r="${ref}" t="s"><v>${c.s}</v></c>`;
          if ('n' in c) return `<c r="${ref}"><v>${c.n}</v></c>`;
          if ('d' in c) return `<c r="${ref}" s="1"><v>${c.d}</v></c>`;
          if ('b' in c) return `<c r="${ref}" t="b"><v>${c.b ? 1 : 0}</v></c>`;
          return `<c r="${ref}"><f>${c.f}</f><v>${c.v}</v></c>`;
        })
        .join('');
      return `<row r="${ri + 1}">${cs}</row>`;
    })
    .join('');
  const merge = merges.length ? `<mergeCells count="${merges.length}">${merges.map((m) => `<mergeCell ref="${m}"/>`).join('')}</mergeCells>` : '';
  return `${XML}<worksheet xmlns="${MAIN}"><sheetData>${cells}</sheetData>${merge}</worksheet>`;
}

/**
 * Two sheets. "Instruments": a header row, then a text, a number, a date (2024-01-01, serial 45292, date format),
 * a boolean and a formula (=B2*2, stored value 4); row 3 has A3:B3 merged with "Dark box" in A3. "Notes": one column.
 */
export async function workbook(): Promise<ArrayBuffer> {
  const strings = ['Name', 'Count', 'Bought', 'Working', 'Double', 'PMT', 'Dark box', 'Note', 'Calibrate weekly'];
  const instruments = sheetXml(
    [
      [{ s: 0 }, { s: 1 }, { s: 2 }, { s: 3 }, { s: 4 }],
      [{ s: 5 }, { n: 2 }, { d: 45292 }, { b: true }, { f: 'B2*2', v: 4 }],
      [{ s: 6 }, null, { d: 45306 }, { b: false }, { f: 'B3*2', v: 0 }],
    ],
    ['A3:B3'],
  );
  const notes = sheetXml([[{ s: 7 }], [{ s: 8 }]]);
  return zip({
    '[Content_Types].xml': `${XML}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/><Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/><Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/></Types>`,
    '_rels/.rels': `${XML}<Relationships xmlns="${PKG_REL}"><Relationship Id="rId1" Type="${REL}/officeDocument" Target="xl/workbook.xml"/></Relationships>`,
    'xl/workbook.xml': `${XML}<workbook xmlns="${MAIN}" xmlns:r="${REL}"><sheets><sheet name="Instruments" sheetId="1" r:id="rId1"/><sheet name="Notes" sheetId="2" r:id="rId2"/></sheets></workbook>`,
    'xl/_rels/workbook.xml.rels': `${XML}<Relationships xmlns="${PKG_REL}"><Relationship Id="rId1" Type="${REL}/worksheet" Target="worksheets/sheet1.xml"/><Relationship Id="rId2" Type="${REL}/worksheet" Target="worksheets/sheet2.xml"/><Relationship Id="rId3" Type="${REL}/styles" Target="styles.xml"/><Relationship Id="rId4" Type="${REL}/sharedStrings" Target="sharedStrings.xml"/></Relationships>`,
    'xl/styles.xml': `${XML}<styleSheet xmlns="${MAIN}"><cellXfs count="2"><xf numFmtId="0"/><xf numFmtId="14" applyNumberFormat="1"/></cellXfs></styleSheet>`,
    'xl/sharedStrings.xml': `${XML}<sst xmlns="${MAIN}" count="${strings.length}" uniqueCount="${strings.length}">${strings.map((s) => `<si><t>${s}</t></si>`).join('')}</sst>`,
    'xl/worksheets/sheet1.xml': instruments,
    'xl/worksheets/sheet2.xml': notes,
  });
}

// ---- Word ----

const W = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main';
// a 1 x 1 PNG
const PNG = Uint8Array.from(atob('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mP8z8BQDwAEhQGAhKmMIQAAAABJRU5ErkJggg=='), (c) => c.charCodeAt(0));

const para = (text: string, style?: string) => `<w:p>${style ? `<w:pPr><w:pStyle w:val="${style}"/></w:pPr>` : ''}<w:r><w:t xml:space="preserve">${text}</w:t></w:r></w:p>`;
const run = (text: string, props = '') => `<w:r>${props ? `<w:rPr>${props}</w:rPr>` : ''}<w:t xml:space="preserve">${text}</w:t></w:r>`;
const listItem = (text: string) => `<w:p><w:pPr><w:numPr><w:ilvl w:val="0"/><w:numId w:val="1"/></w:numPr></w:pPr>${run(text)}</w:p>`;
const picture = (rel: string) =>
  `<w:p><w:r><w:drawing><wp:inline><wp:extent cx="9525" cy="9525"/><wp:docPr id="1" name="Picture"/><a:graphic><a:graphicData uri="http://schemas.openxmlformats.org/drawingml/2006/picture"><pic:pic><pic:nvPicPr><pic:cNvPr id="0" name="p"/><pic:cNvPicPr/></pic:nvPicPr><pic:blipFill><a:blip r:embed="${rel}"/></pic:blipFill><pic:spPr/></pic:pic></a:graphicData></a:graphic></wp:inline></w:drawing></w:r></w:p>`;

/**
 * A report: Title, Heading 1 "Introduction" with bold, italic, underline and struck-through words, an allowed and a
 * refused link, a bullet list, Heading 2 and Heading 3, a table, a PNG and an EMF picture, a footnote, then Heading 1
 * "Results" with one paragraph.
 */
export async function wordDocument(): Promise<ArrayBuffer> {
  const body = [
    para('Lab report', 'Title'),
    para('Introduction', 'Heading1'),
    `<w:p>${run('Bold', '<w:b/>')}${run(' and ')}${run('italic', '<w:i/>')}${run(' and ')}${run('underlined', '<w:u w:val="single"/>')}${run(' and ')}${run('struck', '<w:strike/>')}</w:p>`,
    `<w:p><w:hyperlink r:id="rId3">${run('SSASR')}</w:hyperlink>${run(' and ')}<w:hyperlink r:id="rId4">${run('a script')}</w:hyperlink>${run(' and a note')}<w:r><w:footnoteReference w:id="1"/></w:r></w:p>`,
    listItem('First point'),
    listItem('Second point'),
    para('Details', 'Heading2'),
    para('Deeper', 'Heading3'),
    `<w:tbl><w:tr><w:tc>${para('Cell one')}</w:tc><w:tc>${para('Cell two')}</w:tc></w:tr></w:tbl>`,
    picture('rId5'),
    picture('rId6'),
    para('Results', 'Heading1'),
    para('It worked.'),
  ].join('');
  const style = (id: string, name: string) => `<w:style w:type="paragraph" w:styleId="${id}"><w:name w:val="${name}"/></w:style>`;
  return zip({
    '[Content_Types].xml': `${XML}<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Default Extension="png" ContentType="image/png"/><Default Extension="emf" ContentType="image/x-emf"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/><Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/><Override PartName="/word/numbering.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.numbering+xml"/><Override PartName="/word/footnotes.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.footnotes+xml"/></Types>`,
    '_rels/.rels': `${XML}<Relationships xmlns="${PKG_REL}"><Relationship Id="rId1" Type="${REL}/officeDocument" Target="word/document.xml"/></Relationships>`,
    'word/_rels/document.xml.rels': `${XML}<Relationships xmlns="${PKG_REL}"><Relationship Id="rId1" Type="${REL}/styles" Target="styles.xml"/><Relationship Id="rId2" Type="${REL}/numbering" Target="numbering.xml"/><Relationship Id="rId3" Type="${REL}/hyperlink" Target="https://ssasr.org/" TargetMode="External"/><Relationship Id="rId4" Type="${REL}/hyperlink" Target="javascript:alert(1)" TargetMode="External"/><Relationship Id="rId5" Type="${REL}/image" Target="media/image1.png"/><Relationship Id="rId6" Type="${REL}/image" Target="media/image2.emf"/><Relationship Id="rId7" Type="${REL}/footnotes" Target="footnotes.xml"/></Relationships>`,
    'word/document.xml': `${XML}<w:document xmlns:w="${W}" xmlns:r="${REL}" xmlns:wp="http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing" xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main" xmlns:pic="http://schemas.openxmlformats.org/drawingml/2006/picture"><w:body>${body}</w:body></w:document>`,
    // Word writes built-in style names in lower case
    'word/styles.xml': `${XML}<w:styles xmlns:w="${W}">${style('Title', 'Title')}${style('Heading1', 'heading 1')}${style('Heading2', 'heading 2')}${style('Heading3', 'heading 3')}</w:styles>`,
    'word/numbering.xml': `${XML}<w:numbering xmlns:w="${W}"><w:abstractNum w:abstractNumId="0"><w:lvl w:ilvl="0"><w:numFmt w:val="bullet"/></w:lvl></w:abstractNum><w:num w:numId="1"><w:abstractNumId w:val="0"/></w:num></w:numbering>`,
    'word/footnotes.xml': `${XML}<w:footnotes xmlns:w="${W}"><w:footnote w:id="1">${para('A footnote')}</w:footnote></w:footnotes>`,
    'word/media/image1.png': PNG,
    'word/media/image2.emf': new Uint8Array([1, 0, 0, 0, 0x20, 0x45, 0x4d, 0x46]),
  });
}
