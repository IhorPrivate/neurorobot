import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { useAttemptStart } from '@/hooks/useAttemptStart';

/** "Запустити залік (залишилося N)" in the bottom action area of the Map tab, with its refusal text. */
export function AttemptStartAction(): ReactElement {
  const vm = useAttemptStart();
  return (
    <>
      <CommandMessage message={vm.message} />
      <PrimaryButton onClick={vm.onClick} pending={vm.pending} disabledReason={vm.disabledReason}>
        {vm.label}
      </PrimaryButton>
    </>
  );
}
