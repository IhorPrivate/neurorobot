import type { ReactElement } from 'react';

import { useStaticCheck } from '@/hooks/useStaticCheck';

import { StaticCheckView } from './StaticCheckView';

/** The mini-lab of the Architect and the Trainer: sets sensors, shows what the robot would do. */
export function StaticCheckPanel(): ReactElement {
  return <StaticCheckView {...useStaticCheck()} />;
}
