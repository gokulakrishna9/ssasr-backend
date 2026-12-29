import Box from '@mui/material/Box';
import Typography from '@mui/material/Typography';
import ContentCard from '../ContentCard';
import type { WithSx } from '../../layout/types';

export interface QuestionAnswerListProps extends WithSx {
  heading: string;
  /** Only entries with a non-empty answer are shown; with none, nothing renders. */
  items: { question: string; answer?: string }[];
}

/** Question-and-answer card for Technology pages (content-gaps Req 10.3). */
export default function QuestionAnswerList({ heading, items, sx }: QuestionAnswerListProps) {
  const answered = items.filter((i): i is { question: string; answer: string } => Boolean(i.answer?.trim()));
  if (answered.length === 0) return null;
  return (
    <ContentCard sx={sx}>
      <Typography variant="h5" component="h2" gutterBottom>{heading}</Typography>
      {answered.map((i) => (
        <Box key={i.question} sx={{ mt: 2 }}>
          <Typography variant="subtitle1" component="h3" fontWeight={600}>{i.question}</Typography>
          <Typography variant="body1">{i.answer}</Typography>
        </Box>
      ))}
    </ContentCard>
  );
}
