import { sectionsAt, useCmsPage, useShownAsSubtitle } from './CmsContext';
import CmsSection from './CmsSection';

/** The CMS text of one placement of the page's code tab, for text that sits after the code-driven parts. */
export default function CmsSections({ placement }: { placement: 'TOP' | 'BOTTOM' }) {
  const page = useCmsPage();
  const subtitleId = useShownAsSubtitle();
  return (
    <>
      {sectionsAt(page, placement, subtitleId).map((section) => (
        <CmsSection key={section.id} section={section} />
      ))}
    </>
  );
}