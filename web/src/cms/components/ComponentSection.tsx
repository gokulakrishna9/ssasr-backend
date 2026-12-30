import { Component, Suspense } from 'react';
import type { ErrorInfo, ReactNode } from 'react';
import Skeleton from '@mui/material/Skeleton';
import type { CmsComponent, CmsSection } from '../api/pages';
import { findComponent } from './registry';

/** Leaves out a component section, card and heading included, when its renderer fails (Requirement 11.10). */
export class ComponentErrorBoundary extends Component<{ type: string; children: ReactNode }, { failed: boolean }> {
  state = { failed: false };

  static getDerivedStateFromError() {
    return { failed: true };
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    console.error(`Component section ${this.props.type} could not be shown`, error, info.componentStack);
  }

  render() {
    return this.state.failed ? null : this.props.children;
  }
}

/** True when the website can show this section: text, or a component of a type it knows. */
export function isShowable(section: CmsSection): boolean {
  return section.kind !== 'COMPONENT' || Boolean(section.component && findComponent(section.component.type));
}

/**
 * A component section's content (layout spec, Requirement 11.10): the renderer of its type, loaded as its own chunk.
 * A type the website does not know shows nothing; the caller wraps the section in `ComponentErrorBoundary`, so a
 * renderer that fails leaves the section out and the rest of the page still works.
 */
export default function ComponentSection({ component, label }: { component: CmsComponent; label?: string }) {
  const entry = findComponent(component.type);
  if (!entry) return null;
  const { Renderer } = entry;
  return (
    <Suspense fallback={<Skeleton variant="rounded" height={240} data-testid="component-loading" />}>
      <Renderer config={component.config} label={label} />
    </Suspense>
  );
}
