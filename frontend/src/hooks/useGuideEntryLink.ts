import { useLocation } from 'react-router';

/** Router state of a guide entry link: the page to come back to. */
export interface GuideEntryLinkView {
  state: { from: string };
}

/** State for a link into the guide: `from` is the current path and query, read back by the deck's exit link. */
export function useGuideEntryLink(): GuideEntryLinkView {
  const { pathname, search } = useLocation();
  return { state: { from: pathname + search } };
}
