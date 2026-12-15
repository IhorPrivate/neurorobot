import { useSyncExternalStore } from 'react';

const QUERY = '(prefers-reduced-motion: reduce)';

const getSnapshot = (): boolean => typeof window.matchMedia === 'function' && window.matchMedia(QUERY).matches;
const getServerSnapshot = (): boolean => false;

function subscribe(onChange: () => void): () => void {
  if (typeof window.matchMedia !== 'function') return () => undefined;
  const list = window.matchMedia(QUERY);
  list.addEventListener('change', onChange);
  return () => {
    list.removeEventListener('change', onChange);
  };
}

/**
 * Whether the user asked for reduced motion (`prefers-reduced-motion: reduce`).
 *
 * @returns true when animations must be skipped; follows changes of the setting
 */
export function useReducedMotion(): boolean {
  return useSyncExternalStore(subscribe, getSnapshot, getServerSnapshot);
}
