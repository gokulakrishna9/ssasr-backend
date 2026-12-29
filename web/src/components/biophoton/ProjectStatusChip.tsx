import Chip from '@mui/material/Chip';
import type { Theme } from '@mui/material/styles';
import { mergeSx } from '../../layout/sx';
import type { WithSx } from '../../layout/types';

/** A status key of theme.palette.projectStatus; matches the data layer's ProjectStatus. */
export type ProjectStatusKey = keyof Theme['palette']['projectStatus'];

export interface ProjectStatusChipProps extends WithSx {
  status: ProjectStatusKey;
  /** Visible text, from the data layer (for example "Fundamental Research"). */
  label: string;
}

/** Research pipeline status of a project (content-gaps Req 3.3). Colors come from theme.palette.projectStatus. */
export default function ProjectStatusChip({ status, label, sx }: ProjectStatusChipProps) {
  return (
    <Chip
      size="small"
      label={`Status: ${label}`}
      data-status={status}
      sx={mergeSx(
        (t) => {
          const c = t.palette.projectStatus[status];
          return {
            bgcolor: c.bg,
            color: c.text,
            fontWeight: 600,
            // A light chip needs an edge to stand out on a white card.
            border: `1px solid ${c.bg.toLowerCase() === t.palette.background.paper.toLowerCase() ? t.palette.divider : c.bg}`,
          };
        },
        sx,
      )}
    />
  );
}
