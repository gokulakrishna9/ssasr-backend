import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import ContentCard from '../components/ContentCard';
import type { CmsSection as CmsSectionData } from './api/pages';
import ComponentSection, { ComponentErrorBoundary, isShowable } from './components/ComponentSection';
import RichText from './richtext/RichText';
import type { ImageRenderer } from './richtext/RichText';
import { cardStyleSx } from './layout/cardStyles';
import type { CardStyle } from './layout/types';

/**
 * One Section as a card: the heading as `ContentSection` shows it, then the body, or the component of a component
 * section (layout spec, Requirement 11). The spacing rules are the ones of `ContentSection`, so a page made from
 * Sections looks like a page made from ContentSection components.
 */
export default function CmsSection({
  section,
  imageRenderer,
  cardStyle = 'PLAIN',
  fill = false,
}: {
  section: CmsSectionData;
  imageRenderer?: ImageRenderer;
  /** The look of the card (layout spec, Requirement 9.4). PLAIN is today's card. */
  cardStyle?: CardStyle;
  /** Fill the grid cell, so every section in a row has the row's height (Requirement 9.3). */
  fill?: boolean;
}) {
  if (!isShowable(section)) return null;
  const styleSx = cardStyleSx(cardStyle);
  const component = section.kind === 'COMPONENT' ? section.component : undefined;
  const card = (
    <ContentCard sx={[fill && { flex: 1, width: '100%' }, ...(styleSx ? [styleSx] : [])]}>
      <Box
        component="section"
        sx={{
          my: 3,
          maxWidth: component ? 'none' : '100ch',
          mx: 'auto',
          '& li': { color: 'text.primary' },
          ...(component ? {} : { '& img': { maxWidth: '100%', height: 'auto', display: 'block', marginTop: '35px', marginBottom: '35px' } }),
        }}
      >
        {section.heading && (
          <Typography variant="h2" sx={{ color: 'text.secondary', marginBottom: '2%' }}>
            {section.heading}
          </Typography>
        )}
        {component ? (
          <ComponentSection component={component} label={section.heading} />
        ) : (
          section.body && <RichText doc={section.body} imageRenderer={imageRenderer} />
        )}
      </Box>
    </ContentCard>
  );
  return component ? <ComponentErrorBoundary type={component.type}>{card}</ComponentErrorBoundary> : card;
}
