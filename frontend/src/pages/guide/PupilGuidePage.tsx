import type { ReactElement } from 'react';

import { NotFoundPage } from '@/pages/NotFoundPage';

/** `/guide`: the pupil's guide on the phone; feature 22 replaces the body, in 21 the not-found page. */
export function PupilGuidePage(): ReactElement {
  return <NotFoundPage />;
}
