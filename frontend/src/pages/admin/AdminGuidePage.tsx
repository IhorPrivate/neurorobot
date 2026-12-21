import type { ReactElement } from 'react';

import { GuideRemotePanel } from '@/components/admin/GuideRemotePanel';
import { LecturerGuide } from '@/components/admin/LecturerGuide';
import { useLecturerGuide } from '@/hooks/useLecturerGuide';

/** `/admin/guide`: the lecturer's phone view of the class deck with the projector remote, behind the teacher's login. */
export function AdminGuidePage(): ReactElement {
  const vm = useLecturerGuide();
  return <LecturerGuide {...vm} remote={<GuideRemotePanel index={vm.index} onIndexChange={vm.onIndexChange} />} />;
}
