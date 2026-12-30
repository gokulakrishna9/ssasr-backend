import { afterEach, describe, expect, it, vi } from 'vitest';
import { lazy } from 'react';
import { cleanup, render, screen } from '@testing-library/react';
import { ThemeProvider } from '@mui/material/styles';
import { theme } from '../../theme/theme';
import type { CmsSection as CmsSectionData } from '../api/pages';

/** Layout spec, Requirements 11.8, 11.10 and 18.11: component sections on the website. */

vi.mock('./registry', () => {
  const entry = (type: string, Renderer: unknown) => ({ type, label: type, Renderer, Form: null, defaultConfig: () => ({}), toPreview: (c: unknown) => c, ready: () => true });
  const entries = [
    entry('GREETING', lazy(async () => ({ default: ({ config }: { config: { name: string } }) => <p>Hello {config.name}</p> }))),
    entry('BROKEN', lazy(async () => ({ default: () => { throw new Error('renderer failed'); } }))),
  ];
  return { componentTypes: entries, findComponent: (type: string) => entries.find((e) => e.type === type) };
});

import CmsSection from '../CmsSection';
import SectionGrid from '../layout/SectionGrid';

const component = (id: number, type: string, config: unknown, heading?: string): CmsSectionData => ({
  id,
  placement: 'TOP',
  heading,
  kind: 'COMPONENT',
  component: { type, config },
});
const text = (id: number, words: string): CmsSectionData => ({
  id,
  placement: 'TOP',
  body: { type: 'doc', content: [{ type: 'paragraph', content: [{ type: 'text', text: words }] }] },
});

function show(node: React.ReactNode) {
  return render(<ThemeProvider theme={theme}>{node}</ThemeProvider>);
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe('component sections', () => {
  it('renders a known type from its own chunk, with the heading', async () => {
    show(<CmsSection section={component(1, 'GREETING', { name: 'visitor' }, 'Welcome')} />);
    expect(await screen.findByText('Hello visitor')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Welcome' })).toBeInTheDocument();
  });

  it('leaves out a type the website does not know, so the grid has no empty cell', () => {
    const { container } = show(<SectionGrid sections={[text(1, 'Before'), component(2, 'CHART', {}, 'A chart'), text(3, 'After')]} />);
    expect(screen.getByText('Before')).toBeInTheDocument();
    expect(screen.getByText('After')).toBeInTheDocument();
    expect(screen.queryByText('A chart')).toBeNull();
    expect(container.querySelectorAll('section')).toHaveLength(2);
  });

  it('leaves out a section whose renderer fails, heading and card included, and keeps the rest of the page', async () => {
    vi.spyOn(console, 'error').mockImplementation(() => {});
    show(
      <>
        <CmsSection section={component(1, 'BROKEN', {}, 'Will fail')} />
        <CmsSection section={text(2, 'Still here')} />
      </>,
    );
    expect(await screen.findByText('Still here')).toBeInTheDocument();
    await vi.waitFor(() => expect(screen.queryByText('Will fail')).toBeNull());
  });

  it('shows a text section exactly as before', () => {
    show(<CmsSection section={text(1, 'Plain words')} />);
    expect(screen.getByText('Plain words')).toBeInTheDocument();
  });
});
