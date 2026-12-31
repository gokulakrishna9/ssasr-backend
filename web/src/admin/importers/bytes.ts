/** Whether the value is a file or blob (checked by shape, so it also holds across realms, as in tests). */
function isBlob(input: unknown): input is Blob {
  return typeof input === 'object' && input !== null && typeof (input as Blob).size === 'number' && typeof (input as Blob).slice === 'function';
}

function readWithFileReader(blob: Blob, as: 'buffer' | 'text'): Promise<ArrayBuffer | string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer | string);
    reader.onerror = () => reject(reader.error);
    if (as === 'buffer') reader.readAsArrayBuffer(blob);
    else reader.readAsText(blob);
  });
}

/** The bytes of a file chosen by the Editor, or of bytes already in hand. Read only in the browser, never sent. */
export async function bytesOf(input: Blob | ArrayBuffer): Promise<ArrayBuffer> {
  if (!isBlob(input)) return input;
  return typeof input.arrayBuffer === 'function' ? input.arrayBuffer() : (readWithFileReader(input, 'buffer') as Promise<ArrayBuffer>);
}

/** The text of a file (CSV). */
export async function textOf(input: Blob): Promise<string> {
  return typeof input.text === 'function' ? input.text() : (readWithFileReader(input, 'text') as Promise<string>);
}
