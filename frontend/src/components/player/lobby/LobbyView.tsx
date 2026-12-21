import type { ReactElement } from 'react';

import { GuideEntryLink } from '@/components/guide/GuideEntryLink';
import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import { useLobby } from '@/hooks/useLobby';

import styles from './LobbyView.module.scss';

/** Waiting room: the robot, a short explanation and the readiness toggle. */
export function LobbyView(): ReactElement | null {
  const vm = useLobby();
  if (vm.avatar === null) return null;
  return (
    <section className={styles.lobby} aria-labelledby="lobby-heading">
      <h2 id="lobby-heading" className={styles.heading}>
        {SHELL_TEXTS.LOBBY.WAITING}
      </h2>
      <RobotAvatar avatar={vm.avatar} size={120} title={vm.robotName} />
      <p className={styles.robot}>{SHELL_TEXTS.LOBBY.ROBOT_LINE(vm.robotName)}</p>
      <p className={styles.help}>{SHELL_TEXTS.LOBBY.HELP}</p>
      <GuideEntryLink to={ROUTES.GUIDE} label={SHELL_TEXTS.GUIDE_LINK} />
      <CommandMessage message={vm.message} />
      <PrimaryButton
        variant={vm.ready ? 'secondary' : 'primary'}
        pending={vm.pending}
        disabledReason={vm.disabledReason}
        onClick={vm.toggle}
      >
        {vm.toggleLabel}
      </PrimaryButton>
    </section>
  );
}
