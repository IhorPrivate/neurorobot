import type { ReactElement } from 'react';
import { Route, Routes } from 'react-router';

import { LessonGuidePage } from '@/pages/guide/LessonGuidePage';
import { PupilGuidePage } from '@/pages/guide/PupilGuidePage';
import { NotFoundPage } from '@/pages/NotFoundPage';

/** The `/guide` tree, one lazy chunk: the pupil's guide, the class view and not-found for the rest. */
export function GuideRoutes(): ReactElement {
  return (
    <Routes>
      <Route index element={<PupilGuidePage />} />
      <Route path="lesson" element={<LessonGuidePage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
