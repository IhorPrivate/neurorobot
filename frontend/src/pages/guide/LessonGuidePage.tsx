import type { ReactElement } from 'react';

import { NotFoundPage } from '@/pages/NotFoundPage';

/** `/guide/lesson`: the class view of the guide; feature 23 replaces the body, in 21 the not-found page. */
export function LessonGuidePage(): ReactElement {
  return <NotFoundPage />;
}
