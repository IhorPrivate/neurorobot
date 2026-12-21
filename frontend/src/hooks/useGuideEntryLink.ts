import { useLocation } from 'react-router';

import { LANGUAGE_PARAM } from '@/utils/language';

/** Router state of a guide entry link: the page to come back to. */
export interface GuideEntryLinkView {
  state: { from: string };
}

/**
 * State for a link into the guide: `from` is the current path and query, read back by the deck's exit link. The query
 * loses `lang`, so a language chosen inside the guide is kept on the way back.
 */
export function useGuideEntryLink(): GuideEntryLinkView {
  const { pathname, search } = useLocation();
  const params = new URLSearchParams(search);
  params.delete(LANGUAGE_PARAM);
  const query = params.toString();
  return { state: { from: query === '' ? pathname : `${pathname}?${query}` } };
}
