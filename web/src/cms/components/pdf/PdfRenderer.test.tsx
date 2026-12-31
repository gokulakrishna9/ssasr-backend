import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { cleanup, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { ComponentPdfProvider } from './types';
import type { ComponentPdfProps } from './types';

/** Layout spec, Requirements 13.15 and 13.16: a PDF section on the website, with pdf.js replaced by a fake. */

const pdf = vi.hoisted(() => ({
  getDocument: vi.fn(),
  render: vi.fn(),
  textLayers: 0,
}));

vi.mock('pdfjs-dist/build/pdf.worker.min.mjs?url', () => ({ default: '/assets/pdf.worker.js' }));
vi.mock('pdfjs-dist', () => ({
  GlobalWorkerOptions: {},
  getDocument: pdf.getDocument,
  TextLayer: class {
    render() {
      pdf.textLayers += 1;
      return Promise.resolve();
    }
  },
}));

import PdfRenderer, { PdfViewer } from './PdfRenderer';

function fakeDocument(numPages: number) {
  const page = {
    getViewport: ({ scale }: { scale: number }) => ({ width: 600 * scale, height: 800 * scale }),
    render: (params: unknown) => {
      pdf.render(params);
      return { promise: Promise.resolve() };
    },
    streamTextContent: () => ({}),
  };
  const doc = { numPages, getPage: vi.fn(async () => page), loadingTask: { destroy: vi.fn() } };
  return { doc, task: { promise: Promise.resolve(doc), destroy: vi.fn(async () => undefined) } };
}

beforeEach(() => {
  pdf.getDocument.mockReset();
  pdf.render.mockReset();
  pdf.textLayers = 0;
});
afterEach(() => cleanup());

describe('PdfRenderer', () => {
  it('shows "Document missing" when the document may not be shown, without loading it', () => {
    render(<PdfRenderer config={{ document: null, height: 'MEDIUM' }} label="Annual report" />);
    expect(screen.getByRole('img', { name: 'Document missing: Annual report' })).toBeInTheDocument();
    expect(pdf.getDocument).not.toHaveBeenCalled();
  });

  it('uses the component the admin preview provides instead of the viewer', () => {
    const Preview = ({ title, height }: ComponentPdfProps) => <p>Preview of {title}, {height}</p>;
    render(
      <ComponentPdfProvider value={Preview}>
        <PdfRenderer config={{ document: { id: 3, kind: 'DOCUMENT', src: '/media/3', title: 'Prospectus' }, height: 'TALL' }} />
      </ComponentPdfProvider>,
    );
    expect(screen.getByText('Preview of Prospectus, TALL')).toBeInTheDocument();
    expect(pdf.getDocument).not.toHaveBeenCalled();
  });
});

describe('PdfViewer', () => {
  it('loads the file of this site without scripts or XFA, draws page 1 with its text layer, and pages through', async () => {
    const { task } = fakeDocument(3);
    pdf.getDocument.mockReturnValue(task);
    render(<PdfViewer src="/media/3" title="Prospectus" height="SHORT" />);
    expect(await screen.findByText('Page 1 of 3')).toBeInTheDocument();
    expect(pdf.getDocument).toHaveBeenCalledWith({ url: '/media/3', enableXfa: false, withCredentials: false });
    await waitFor(() => expect(pdf.textLayers).toBe(1));
    expect(screen.getByRole('region', { name: 'PDF document: Prospectus' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Download' })).toHaveAttribute('href', '/media/3');

    expect(screen.getByRole('button', { name: 'Previous page' })).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    await userEvent.click(screen.getByRole('button', { name: 'Next page' }));
    expect(screen.getByText('Page 3 of 3')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Next page' })).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: 'Previous page' }));
    expect(screen.getByText('Page 2 of 3')).toBeInTheDocument();
  });

  it('zooms in and out from 100 % and goes back to the page width', async () => {
    const { task } = fakeDocument(1);
    pdf.getDocument.mockReturnValue(task);
    render(<PdfViewer src="/media/3" title="Prospectus" height="MEDIUM" />);
    await screen.findByText('Page 1 of 1');
    const fit = screen.getByRole('button', { name: 'Fit width' });
    expect(fit).toBeDisabled();
    await userEvent.click(screen.getByRole('button', { name: 'Zoom in' }));
    await waitFor(() => expect(pdf.render).toHaveBeenLastCalledWith(expect.objectContaining({ viewport: { width: 750, height: 1000 } })));
    await userEvent.click(screen.getByRole('button', { name: 'Zoom out' }));
    await userEvent.click(screen.getByRole('button', { name: 'Zoom out' }));
    await waitFor(() => expect(pdf.render).toHaveBeenLastCalledWith(expect.objectContaining({ viewport: { width: 450, height: 600 } })));
    expect(fit).toBeEnabled();
    await userEvent.click(fit);
    expect(fit).toBeDisabled();
  });

  it('refuses an address of another site, and offers the download when the file cannot be read', async () => {
    const { unmount } = render(<PdfViewer src="https://elsewhere.example/a.pdf" title="Elsewhere" height="MEDIUM" />);
    expect(screen.getByRole('img', { name: 'Document missing: Elsewhere' })).toBeInTheDocument();
    expect(pdf.getDocument).not.toHaveBeenCalled();
    unmount();

    pdf.getDocument.mockReturnValue({ promise: Promise.reject(new Error('bad file')), destroy: vi.fn(async () => undefined) });
    render(<PdfViewer src="/media/4" title="Broken" height="MEDIUM" />);
    expect(await screen.findByRole('img', { name: 'Document missing: Broken' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Download it' })).toHaveAttribute('href', '/media/4');
  });

  it('stops loading when it is removed', async () => {
    const { task } = fakeDocument(2);
    pdf.getDocument.mockReturnValue(task);
    const { unmount } = render(<PdfViewer src="/media/3" title="Prospectus" height="MEDIUM" />);
    unmount();
    expect(task.destroy).toHaveBeenCalled();
  });
});
