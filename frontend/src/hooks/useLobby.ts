import { useCallback } from 'react';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useControlLock } from '@/hooks/useControlLock';
import { useReady } from '@/hooks/useReady';
import type { AvatarDto } from '@/types';

/** View model of the lobby. */
export interface UseLobbyResult {
  robotName: string;
  avatar: AvatarDto | null;
  ready: boolean;
  /** Label of the toggle: what pressing it will do. */
  toggleLabel: string;
  toggle: () => void;
  pending: boolean;
  message: string | null;
  disabledReason: string | null;
}

/**
 * Lobby: the pupil's robot and the readiness toggle.
 *
 * @returns what `LobbyView` draws
 */
export function useLobby(): UseLobbyResult {
  const { snapshot } = usePlayerContext();
  const lock = useControlLock();
  const { ready, setReady, pending, message } = useReady();
  const toggle = useCallback(() => {
    void setReady(!ready);
  }, [setReady, ready]);
  return {
    robotName: snapshot?.participant.robotName ?? '',
    avatar: snapshot?.participant.avatar ?? null,
    ready,
    toggleLabel: ready ? SHELL_TEXTS.LOBBY.NOT_READY : SHELL_TEXTS.LOBBY.READY,
    toggle,
    pending,
    message,
    disabledReason: lock.locked ? lock.reason : null,
  };
}
