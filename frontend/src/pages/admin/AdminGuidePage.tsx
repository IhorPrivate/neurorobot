import type { ReactElement } from 'react';

import { LecturerGuide } from '@/components/admin/LecturerGuide';
import { useLecturerGuide } from '@/hooks/useLecturerGuide';

/** `/admin/guide`: the lecturer's phone view of the class deck, behind the teacher's login. */
export function AdminGuidePage(): ReactElement {
  const vm = useLecturerGuide();
  return <LecturerGuide {...vm} />;
}
