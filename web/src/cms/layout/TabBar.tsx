import Tab from '@mui/material/Tab';
import Tabs from '@mui/material/Tabs';
import type { TabStyle } from './types';

export interface TabBarProps {
  tabs: { slug: string; title: string }[];
  value: string | false;
  onChange: (slug: string) => void;
  tabStyle: TabStyle;
  /** SIDE on a screen of md and wider: a vertical bar. Otherwise the bar is horizontal. */
  vertical?: boolean;
  /**
   * A lower bar (40 px tabs, 8 px below) for the BioPhoton section pages, whose Tabs were sub-pages: it takes the place
   * of the content's top padding, so each Tab keeps the height budget its sub-page had (Requirement 17.13).
   */
  dense?: boolean;
}

/**
 * The tab bar in the page's Tab_Style (layout spec, Requirement 9.5). Every style is the MUI Tabs component, so the
 * keyboard and screen-reader behaviour is the same: PILLS hides the indicator and draws rounded buttons; SIDE is a
 * vertical bar beside the content (the caller decides when, falling back to STANDARD below md).
 */
export default function TabBar({ tabs, value, onChange, tabStyle, vertical = false, dense = false }: TabBarProps) {
  const pills = tabStyle === 'PILLS';
  return (
    <Tabs
      value={value}
      onChange={(_, slug: string) => onChange(slug)}
      orientation={vertical ? 'vertical' : 'horizontal'}
      variant="scrollable"
      aria-label="Page tabs"
      data-tab-style={vertical ? 'SIDE' : pills ? 'PILLS' : 'STANDARD'}
      TabIndicatorProps={pills ? { sx: { display: 'none' } } : undefined}
      sx={[
        { mb: vertical ? 0 : dense ? 1 : 2 },
        dense && !vertical && { minHeight: 40, '& .MuiTab-root': { minHeight: 40, py: 1 } },
        vertical && { borderRight: 1, borderColor: 'divider', minWidth: 200 },
        pills && {
          '& .MuiTabs-flexContainer': { gap: 1 },
          '& .MuiTab-root': { borderRadius: 999, minHeight: 36, px: 2, py: 0.5, textTransform: 'none' },
          '& .MuiTab-root.Mui-selected': { bgcolor: 'primary.main', color: 'primary.contrastText' },
        },
      ]}
    >
      {tabs.map((t) => (
        <Tab key={t.slug} value={t.slug} label={t.title} sx={vertical ? { alignItems: 'flex-start', textAlign: 'left' } : undefined} />
      ))}
    </Tabs>
  );
}
