import { useId, useState } from 'react';
import type { FormEvent } from 'react';
import Alert from '@mui/material/Alert';
import Box from '@mui/material/Box';
import Button from '@mui/material/Button';
import Checkbox from '@mui/material/Checkbox';
import FormControl from '@mui/material/FormControl';
import FormControlLabel from '@mui/material/FormControlLabel';
import FormGroup from '@mui/material/FormGroup';
import FormHelperText from '@mui/material/FormHelperText';
import FormLabel from '@mui/material/FormLabel';
import Link from '@mui/material/Link';
import MenuItem from '@mui/material/MenuItem';
import Stack from '@mui/material/Stack';
import TextField from '@mui/material/TextField';
import Typography from '@mui/material/Typography';
import type { WithSx } from '../../layout/types';

/** One form field (structural copy of the data layer's EnquiryField; components do not import data). */
export interface EnquiryFormField {
  name: string;
  label: string;
  type: 'text' | 'email' | 'tel' | 'select' | 'multiselect' | 'textarea' | 'checkbox';
  required: boolean;
  options?: string[];
}

export interface EnquiryFormText {
  required: (label: string) => string;
  invalidEmail: string;
  consentRequired: string;
  sentHeading: string;
  sentBody: (address: string) => string;
  copyLabel: string;
  copiedLabel: string;
  editLabel: string;
  privacyLabel: string;
}

export interface EnquiryFormProps extends WithSx {
  fields: EnquiryFormField[];
  /** Recipient address. */
  mailto: string;
  subject: string;
  submitLabel: string;
  text: EnquiryFormText;
  /** Shown next to the submit button once a privacy page exists (content-gaps Req 14.4). */
  privacyHref?: string;
  /** Opens the composed mailto: URL. Injected so tests can check the URL. */
  openMail?: (url: string) => void;
}

type Values = Record<string, string | string[] | boolean>;

const emptyValue = (f: EnquiryFormField) => (f.type === 'multiselect' ? [] : f.type === 'checkbox' ? false : '');

function isEmpty(v: Values[string]): boolean {
  if (Array.isArray(v)) return v.length === 0;
  if (typeof v === 'boolean') return !v;
  return !v.trim();
}

/** Validation on submit, as on the General Contact form (content-gaps Req 16.3). */
export function validateEnquiry(fields: EnquiryFormField[], values: Values, text: EnquiryFormText) {
  const errors: Record<string, string> = {};
  for (const f of fields) {
    const v = values[f.name];
    if (f.required && isEmpty(v)) errors[f.name] = f.type === 'checkbox' ? text.consentRequired : text.required(f.label);
    else if (f.type === 'email' && typeof v === 'string' && v.trim() && !v.includes('@')) errors[f.name] = text.invalidEmail;
  }
  return errors;
}

/** Plain-text message body: one "Label: value" line per filled field (checkboxes left out). */
export function composeBody(fields: EnquiryFormField[], values: Values): string {
  return fields
    .filter((f) => f.type !== 'checkbox' && !isEmpty(values[f.name]))
    .map((f) => {
      const v = values[f.name];
      const text = Array.isArray(v) ? v.join(', ') : String(v).trim();
      return f.type === 'textarea' ? `${f.label}:\n${text}` : `${f.label}: ${text}`;
    })
    .join('\n\n');
}

export const mailtoUrl = (address: string, subject: string, body: string) =>
  `mailto:${address}?subject=${encodeURIComponent(subject)}&body=${encodeURIComponent(body)}`;

const defaultOpenMail = (url: string) => {
  window.location.href = url;
};

/** Data-driven enquiry form that composes an email (content-gaps Req 16). */
export default function EnquiryForm({
  fields,
  mailto,
  subject,
  submitLabel,
  text,
  privacyHref,
  openMail = defaultOpenMail,
  sx,
}: EnquiryFormProps) {
  const formId = useId();
  const [values, setValues] = useState<Values>(() => Object.fromEntries(fields.map((f) => [f.name, emptyValue(f)])));
  const [errors, setErrors] = useState<Record<string, string>>({});
  const [sentBody, setSentBody] = useState<string | null>(null);
  const [copied, setCopied] = useState(false);

  const set = (name: string, v: Values[string]) => setValues((prev) => ({ ...prev, [name]: v }));
  const errorId = (name: string) => `${formId}-${name}-error`;

  const onSubmit = (e: FormEvent) => {
    e.preventDefault();
    const found = validateEnquiry(fields, values, text);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    const body = composeBody(fields, values);
    setSentBody(body);
    setCopied(false);
    openMail(mailtoUrl(mailto, subject, body));
  };

  if (sentBody !== null) {
    return (
      <Stack spacing={2} sx={sx}>
        <Alert severity="success">
          <Typography component="h2" variant="subtitle1" fontWeight={600}>{text.sentHeading}</Typography>
          {text.sentBody(mailto)}
        </Alert>
        <TextField
          label={`To: ${mailto} · Subject: ${subject}`}
          value={sentBody}
          multiline
          minRows={4}
          fullWidth
          InputProps={{ readOnly: true }}
        />
        <Stack direction="row" spacing={2} useFlexGap flexWrap="wrap">
          <Button
            variant="contained"
            disableElevation
            onClick={async () => {
              await navigator.clipboard?.writeText(`To: ${mailto}\nSubject: ${subject}\n\n${sentBody}`);
              setCopied(true);
            }}
          >
            {copied ? text.copiedLabel : text.copyLabel}
          </Button>
          <Button variant="outlined" onClick={() => setSentBody(null)}>{text.editLabel}</Button>
        </Stack>
      </Stack>
    );
  }

  return (
    <Box component="form" noValidate onSubmit={onSubmit} sx={sx}>
      {/* From md, short fields and text areas sit in pairs; option groups and the consent box take a full row. */}
      <Box sx={{ display: 'grid', gap: 2.5, gridTemplateColumns: { xs: '1fr', md: '1fr 1fr' }, '& > .full': { gridColumn: '1 / -1' } }}>
        {fields.map((f) => {
          const error = errors[f.name];
          const v = values[f.name];
          if (f.type === 'checkbox') {
            return (
              <FormControl key={f.name} className="full" error={Boolean(error)} required={f.required}>
                <FormControlLabel
                  control={
                    <Checkbox
                      checked={v === true}
                      onChange={(e) => set(f.name, e.target.checked)}
                      inputProps={{ 'aria-describedby': error ? errorId(f.name) : undefined, 'aria-required': f.required }}
                    />
                  }
                  label={f.label}
                />
                {error && <FormHelperText id={errorId(f.name)}>{error}</FormHelperText>}
              </FormControl>
            );
          }
          if (f.type === 'multiselect') {
            const selected = Array.isArray(v) ? v : [];
            return (
              <FormControl
                key={f.name}
                className="full"
                component="fieldset"
                error={Boolean(error)}
                aria-describedby={error ? errorId(f.name) : undefined}
              >
                <FormLabel component="legend">{f.label}</FormLabel>
                <FormGroup row>
                  {(f.options ?? []).map((o) => (
                    <FormControlLabel
                      key={o}
                      label={o}
                      control={
                        <Checkbox
                          checked={selected.includes(o)}
                          onChange={(e) => set(f.name, e.target.checked ? [...selected, o] : selected.filter((x) => x !== o))}
                        />
                      }
                    />
                  ))}
                </FormGroup>
                {error && <FormHelperText id={errorId(f.name)}>{error}</FormHelperText>}
              </FormControl>
            );
          }
          return (
            <TextField
              key={f.name}
              id={`${formId}-${f.name}`}
              name={f.name}
              label={f.label}
              type={f.type === 'textarea' || f.type === 'select' ? undefined : f.type}
              select={f.type === 'select'}
              multiline={f.type === 'textarea'}
              minRows={f.type === 'textarea' ? 4 : undefined}
              required={f.required}
              value={typeof v === 'string' ? v : ''}
              onChange={(e) => set(f.name, e.target.value)}
              error={Boolean(error)}
              // TextField links the helper text to the input through aria-describedby (its id is "<id>-helper-text").
              helperText={error}
              fullWidth
            >
              {f.type === 'select' && [<MenuItem key="" value="">—</MenuItem>, ...(f.options ?? []).map((o) => <MenuItem key={o} value={o}>{o}</MenuItem>)]}
            </TextField>
          );
        })}
        <Stack className="full" direction="row" spacing={2} alignItems="center" useFlexGap flexWrap="wrap">
          <Button type="submit" variant="contained" size="large" disableElevation>{submitLabel}</Button>
          {privacyHref && <Link href={privacyHref}>{text.privacyLabel}</Link>}
        </Stack>
      </Box>
    </Box>
  );
}
