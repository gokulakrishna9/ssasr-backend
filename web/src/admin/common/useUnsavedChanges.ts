import { useEffect } from 'react';
import { useBlocker } from 'react-router-dom';

export const LEAVE_MESSAGE = 'You have changes that are not saved. Leave this page and lose them?';

/**
 * Warns before the Editor leaves a screen with unsaved changes (Requirement 9.11): a confirm for links inside the app,
 * the browser's own dialog for a reload, a closed tab or another address.
 */
export default function useUnsavedChanges(dirty: boolean): void {
  const blocker = useBlocker(({ currentLocation, nextLocation }) => dirty && currentLocation.pathname !== nextLocation.pathname);
  useEffect(() => {
    if (blocker.state !== 'blocked') return;
    if (window.confirm(LEAVE_MESSAGE)) blocker.proceed();
    else blocker.reset();
  }, [blocker]);
  useEffect(() => {
    if (!dirty) return;
    const handler = (e: BeforeUnloadEvent) => {
      e.preventDefault();
      e.returnValue = '';
    };
    window.addEventListener('beforeunload', handler);
    return () => window.removeEventListener('beforeunload', handler);
  }, [dirty]);
}