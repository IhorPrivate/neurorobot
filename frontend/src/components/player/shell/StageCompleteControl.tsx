import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { useStageCompleteControl } from '@/hooks/useStageCompleteControl';

import styles from './StageCompleteControl.module.scss';

const TEXTS = SHELL_TEXTS.STAGE_COMPLETE;

/** "I finished the level" with a second, confirming step: it cannot be undone. */
export function StageCompleteControl(): ReactElement | null {
  const vm = useStageCompleteControl();
  if (!vm.visible) return null;
  return (
    <div className={styles.control}>
      <CommandMessage message={vm.message} />
      {vm.confirming ? (
        <>
          <p className={styles.warning}>{TEXTS.WARNING}</p>
          <div className={styles.row}>
            <PrimaryButton variant="danger" pending={vm.pending} disabledReason={vm.disabledReason} onClick={vm.confirm}>
              {TEXTS.CONFIRM}
            </PrimaryButton>
            <PrimaryButton variant="secondary" onClick={vm.cancel}>
              {TEXTS.CANCEL}
            </PrimaryButton>
          </div>
        </>
      ) : (
        <PrimaryButton variant="secondary" disabledReason={vm.disabledReason} onClick={vm.ask}>
          {TEXTS.ASK}
        </PrimaryButton>
      )}
    </div>
  );
}
