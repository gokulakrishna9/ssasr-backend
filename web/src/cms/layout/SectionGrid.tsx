import Box from '@mui/material/Box';
import Grid from '@mui/material/Grid';
import type { CmsSection as CmsSectionData } from '../api/pages';
import CmsSection from '../CmsSection';
import { isShowable } from '../components/ComponentSection';
import type { ImageRenderer } from '../richtext/RichText';
import { usePreviewBreakpoint } from './LayoutPreviewContext';
import { isDefaultLayout, layoutOf } from './types';

/**
 * The sections of one placement of a tab on a 12-column MUI Grid (layout spec, Requirement 9, D15). Sections flow
 * left to right in their order and wrap; a section with `newRow` starts a new line; every section in a line has the
 * line's height. When every section has the default layout, they render exactly as before the layout editor (one
 * card per row, no grid), so existing pages keep their measured heights.
 */
export default function SectionGrid({ sections: all, imageRenderer }: { sections: CmsSectionData[]; imageRenderer?: ImageRenderer }) {
  const preview = usePreviewBreakpoint();
  // A component of a type the website does not know is left out, so it leaves no empty cell (Requirement 11.10).
  const sections = all.filter(isShowable);
  if (sections.every((s) => isDefaultLayout(s.layout))) {
    return (
      <>
        {sections.map((s) => (
          <CmsSection key={s.id} section={s} imageRenderer={imageRenderer} />
        ))}
      </>
    );
  }
  return (
    <Grid container spacing={3} alignItems="stretch" data-section-grid="">
      {sections.flatMap((s, i) => {
        const layout = layoutOf(s);
        // In the admin preview the chosen screen size decides; on the website MUI's breakpoints do.
        const widths = preview ? { xs: layout[preview] } : { xs: layout.xs, sm: layout.sm, md: layout.md, lg: layout.lg };
        const cell = (
          <Grid item key={s.id} {...widths} sx={{ display: 'flex' }} data-section-cell="" data-card-style={layout.cardStyle}>
            <CmsSection section={s} imageRenderer={imageRenderer} cardStyle={layout.cardStyle} fill />
          </Grid>
        );
        // A zero-height full-width box ends the line; it is not a grid item, so it adds no spacing.
        return layout.newRow && i > 0
          ? [<Box key={`row-${s.id}`} aria-hidden data-row-break="" sx={{ flexBasis: '100%', height: 0 }} />, cell]
          : [cell];
      })}
    </Grid>
  );
}
