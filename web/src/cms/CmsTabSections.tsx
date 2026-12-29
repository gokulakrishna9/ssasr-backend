import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import { useSearchParams } from 'react-router-dom';
import type { CmsPage } from './api/pages';
import { useShownAsSubtitle } from './CmsContext';
import CmsSection from './CmsSection';

/** The Sections of the selected Tab, with a Tab bar only when the page has more than one Tab (`?tab=<slug>`). */
export default function CmsTabSections({ page }: { page: CmsPage }) {
  const [params, setParams] = useSearchParams();
  const subtitleId = useShownAsSubtitle();
  const selected = page.tabs.find((t) => t.slug === params.get('tab')) ?? page.tabs[0];
  return (
    <>
      {page.tabs.length > 1 && (
        <Tabs
          value={selected?.slug ?? false}
          onChange={(_, slug: string) => {
            const next = new URLSearchParams(params);
            if (slug === page.tabs[0].slug) next.delete('tab');
            else next.set('tab', slug);
            setParams(next);
          }}
          variant="scrollable"
          aria-label="Page tabs"
          sx={{ mb: 2 }}
        >
          {page.tabs.map((t) => (
            <Tab key={t.slug} value={t.slug} label={t.title} />
          ))}
        </Tabs>
      )}
      {selected?.sections.filter((s) => s.id !== subtitleId).map((section) => <CmsSection key={section.id} section={section} />)}
    </>
  );
}