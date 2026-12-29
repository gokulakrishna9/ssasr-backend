import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import ContentCard from '../components/ContentCard';
import type { CmsSection as CmsSectionData } from './api/pages';
import RichText from './richtext/RichText';
import type { ImageRenderer } from './richtext/RichText';

/**
 * One Section as a card: the heading as `ContentSection` shows it, then the body. The spacing rules are the ones of
 * `ContentSection`, so a page made from Sections looks like a page made from ContentSection components.
 */
export default function CmsSection({ section, imageRenderer }: { section: CmsSectionData; imageRenderer?: ImageRenderer }) {
  return (
    <ContentCard>
      <Box
        component="section"
        sx={{
          my: 3,
          maxWidth: '100ch',
          mx: 'auto',
          '& li': { color: 'text.primary' },
          '& img': { maxWidth: '100%', height: 'auto', display: 'block', marginTop: '35px', marginBottom: '35px' },
        }}
      >
        {section.heading && (
          <Typography variant="h2" sx={{ color: 'text.secondary', marginBottom: '2%' }}>
            {section.heading}
          </Typography>
        )}
        <RichText doc={section.body} imageRenderer={imageRenderer} />
      </Box>
    </ContentCard>
  );
}