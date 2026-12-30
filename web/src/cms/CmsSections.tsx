import { sectionsAt, useCmsPage, useShownAsSubtitle } from './CmsContext';
import SectionGrid from './layout/SectionGrid';

/** The CMS text of one placement of the page's code tab, for text that sits after the code-driven parts. */
export default function CmsSections({ placement }: { placement: 'TOP' | 'BOTTOM' }) {
  const page = useCmsPage();
  const subtitleId = useShownAsSubtitle();
  return (
    <SectionGrid sections={sectionsAt(page, placement, subtitleId)} />
  );
}