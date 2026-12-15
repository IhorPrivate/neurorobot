import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { LOCK, SHELL_TEXTS } from '@/constants/playerTexts';
import { setReady } from '@/services/participantService';
import { aPlayerSnapshot, renderWithPlayer } from '@/test/playerBuilders';

import { LobbyView } from './LobbyView';

vi.mock('@/services/participantService');

const T = SHELL_TEXTS.LOBBY;

describe('LobbyView', () => {
  // Red when the toggle always sends `ready: true`: a ready pupil could never step back.
  it('T37 "Я готовий" sends ready: true with the expected version; a READY pupil sees the other label and sends false', async () => {
    const user = userEvent.setup();
    const snapshot = aPlayerSnapshot();
    const ok = { stateVersion: 8, participant: { ...snapshot.participant, status: 'READY' as const }, stages: snapshot.stages };
    vi.mocked(setReady).mockResolvedValue(ok);
    const first = renderWithPlayer(<LobbyView />, { snapshot: { ...snapshot, participant: { ...snapshot.participant, status: 'JOINED' } } });

    await user.click(screen.getByRole('button', { name: T.READY }));

    await waitFor(() => {
      expect(setReady).toHaveBeenCalledTimes(1);
    });
    expect(vi.mocked(setReady).mock.calls[0]?.[0]).toMatchObject({ ready: true, expectedStateVersion: 7 });
    await waitFor(() => {
      expect(first.dispatch).toHaveBeenCalledWith({ type: 'state/patched', stateVersion: 8, patch: { participant: ok.participant, stages: ok.stages } });
    });
    first.unmount();

    vi.mocked(setReady).mockClear();
    renderWithPlayer(<LobbyView />, { snapshot: { ...snapshot, participant: { ...snapshot.participant, status: 'READY' } } });
    expect(screen.queryByRole('button', { name: T.READY })).not.toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: T.NOT_READY }));

    await waitFor(() => {
      expect(setReady).toHaveBeenCalledTimes(1);
    });
    expect(vi.mocked(setReady).mock.calls[0]?.[0]).toMatchObject({ ready: false, expectedStateVersion: 7 });
  });

  // Red when the lock is ignored: a pupil who is offline could press and get a silent failure.
  it('T104 while locked the toggle is disabled with the lock text; without a snapshot nothing is drawn', () => {
    const locked = renderWithPlayer(<LobbyView />, { connection: { status: 'offline' } });
    expect(screen.getByRole('button', { name: T.READY })).toBeDisabled();
    expect(screen.getByText(LOCK.OFFLINE)).toBeVisible();
    locked.unmount();

    const empty = renderWithPlayer(<LobbyView />, { snapshot: null });
    expect(empty.container).toBeEmptyDOMElement();
  });
});
