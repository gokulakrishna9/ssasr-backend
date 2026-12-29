import { Alert, Card, CardContent, Chip, Stack, Typography } from '@mui/material';
import Grid from '@mui/material/Grid';
import CmsOr from '../../cms/CmsOr';
import PageShell from '../../components/biophoton/PageShell';
import { SPACING } from '../../layout';
import CtaButton from '../../components/biophoton/CtaButton';
import equipment, { equipmentStatusLabels } from '../../data/biophoton/equipment';
import facilities from '../../data/biophoton/facilities';
import type { Equipment } from '../../data/biophoton/types';

const facilityName = (id: string) => facilities.find((f) => f.id === id)?.shortName;
const priority = equipment.filter((e) => e.currentStatus !== 'operational');
const inUse = equipment.filter((e) => e.currentStatus === 'operational');

const EquipmentCards = ({ items }: { items: Equipment[] }) => (
  <Grid container spacing={SPACING.card.gap} sx={{ mb: 4 }}>
    {items.map((item) => (
      <Grid item key={item.id} xs={12} sm={6} md={4} xl={2.4}>
        <Card variant="outlined" sx={{ height: '100%' }}>
          <CardContent>
            <Typography variant="h6" component="h3" color="text.secondary">{item.name}</Typography>
            {item.function && <Typography variant="body2" sx={{ mt: 1 }}>{item.function}</Typography>}
            <Stack direction="row" spacing={1} useFlexGap flexWrap="wrap" sx={{ mt: 1.5 }}>
              <Chip size="small" label={equipmentStatusLabels[item.currentStatus]} />
              {facilityName(item.facility) && <Chip size="small" variant="outlined" label={facilityName(item.facility)} />}
            </Stack>
            {item.approvedCost && <Typography variant="body2" sx={{ mt: 1 }}>Cost: {item.approvedCost}</Typography>}
          </CardContent>
        </Card>
      </Grid>
    ))}
  </Grid>
);

const FundResearchEquipment = () => (
  <PageShell
    title="Equipment"
    subtitle="Priority equipment for SSASR research."
    breadcrumbs={[{ label: 'Home', to: '/' }, { label: 'Fund Research' }, { label: 'Equipment' }]}
  >
    <CmsOr placement="TOP" fallback={
      <>
      <Typography variant="h5" component="h2" gutterBottom data-card-exempt="heading of a card list">Priority equipment</Typography>
      <EquipmentCards items={priority} />
      <Alert severity="info" sx={{ mb: 4 }}>
        Costs and funding gaps will be published once SSASR approves an equipment plan.
      </Alert>
      <Typography variant="h5" component="h2" gutterBottom data-card-exempt="heading of a card list">Instruments in use</Typography>
      <EquipmentCards items={inUse} />
      </>
    } />
    <Stack direction="row">
      <CtaButton to="/biophoton/contact/funding-inquiry" label="Make a funding inquiry" />
    </Stack>
  </PageShell>
);

export default FundResearchEquipment;
