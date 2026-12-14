import { act, fireEvent, render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { getPlayerSnapshot, recoverParticipant } from '@/services/participantService';
import { aPlayerSnapshot, aProblem } from '@/test/playerBuilders';
import { COMMAND_TEXTS } from '@/constants/playerTexts';

import { RecoverPage } from './RecoverPage';

vi.mock('@/services/participantService');

const T = SHELL_TEXTS.RECOVER;

/** The recovery page with a stand-in for the play page. */
function renderRecover() {
  return render(
    <MemoryRouter initialEntries={['/player/recover']}>
      <Routes>
        <Route path="/player/recover" element={<RecoverPage />} />
        <Route path="/player/play" element={<p>Игровая страница</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  // No cookie unless a row says otherwise: a 401 of recover is followed by one snapshot read (R1-11).
  vi.mocked(recoverParticipant).mockReset();
  vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
});

describe('RecoverPage', () => {
  // Red when the page navigates on a failure too: a wrong code would open a play page with no cookie.
  it('T36 RECOVERY_FAILED shows its text; success goes to /player/play', async () => {
    const user = userEvent.setup();
    vi.mocked(recoverParticipant).mockRejectedValueOnce(aProblem(401, 'RECOVERY_FAILED')).mockResolvedValueOnce({ participantId: 'p1', sessionId: 's1', stateVersion: 3 });
    renderRecover();

    await user.type(screen.getByLabelText(T.CODE), 'abcd23');
    await user.type(screen.getByLabelText(T.RECOVERY_CODE), 'kmnp2345');
    expect(screen.getByLabelText(T.RECOVERY_CODE)).toHaveValue('KMNP-2345');
    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    expect(await screen.findByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.RECOVERY_FAILED);
    expect(screen.getByRole('heading', { level: 1, name: T.HEADING })).toBeVisible();
    expect(recoverParticipant).toHaveBeenCalledWith({ sessionCode: 'ABCD23', recoveryCode: 'KMNP-2345' });

    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    expect(await screen.findByText('Игровая страница')).toBeVisible();
    await waitFor(() => {
      expect(recoverParticipant).toHaveBeenCalledTimes(2);
    });
  });

  // Red when the page sends without validating: a typo would cost a request and a rate-limit slot.
  it('T91 incomplete codes show their field errors and send no request', async () => {
    const user = userEvent.setup();
    renderRecover();

    await user.type(screen.getByLabelText(T.CODE), 'ABC');
    await user.type(screen.getByLabelText(T.RECOVERY_CODE), 'ABCD');
    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(T.CODE_INVALID);
    expect(screen.getByLabelText(T.RECOVERY_CODE)).toHaveAccessibleDescription(T.RECOVERY_CODE_INVALID);
    expect(recoverParticipant).not.toHaveBeenCalled();
  });

  // Red when a network error shows nothing: the pupil would press again and again without a word.
  it('T92 a network error and RATE_LIMITED show their texts', async () => {
    const user = userEvent.setup();
    vi.mocked(recoverParticipant).mockRejectedValueOnce(new Error('Network Error')).mockRejectedValueOnce(aProblem(429, 'RATE_LIMITED', { retryAfterSeconds: 9 }));
    renderRecover();
    await user.type(screen.getByLabelText(T.CODE), 'ABCD23');
    await user.type(screen.getByLabelText(T.RECOVERY_CODE), 'KMNP2345');

    await user.click(screen.getByRole('button', { name: T.SUBMIT }));
    expect(await screen.findByRole('alert')).toHaveTextContent(COMMAND_TEXTS.NETWORK);
    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(COMMAND_TEXTS.RATE_LIMITED(9));
    });
  });

  // Red when the page shows only the general text: the pupil would not learn that the code is the problem.
  it('T109b a session code the server does not know shows its text', async () => {
    const user = userEvent.setup();
    vi.mocked(recoverParticipant).mockRejectedValueOnce(aProblem(404, 'SESSION_NOT_FOUND'));
    renderRecover();
    await user.type(screen.getByLabelText(T.CODE), 'ABCD23');
    await user.type(screen.getByLabelText(T.RECOVERY_CODE), 'KMNP2345');

    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    expect(await screen.findByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.SESSION_NOT_FOUND);
  });

  // Red when the second submit resolves at once: the page would open /player/play before the cookie is set.
  it('T143 two quick submits send one request and navigate once after it resolves', async () => {
    const user = userEvent.setup();
    let finish: (value: { participantId: string; sessionId: string; stateVersion: number }) => void = () => undefined;
    vi.mocked(recoverParticipant).mockImplementation(() => new Promise((resolve) => { finish = resolve; }));
    renderRecover();
    await user.type(screen.getByLabelText(T.CODE), 'ABCD23');
    await user.type(screen.getByLabelText(T.RECOVERY_CODE), 'KMNP2345');

    const field = screen.getByLabelText(T.CODE);
    fireEvent.submit(field);
    fireEvent.submit(field);
    await act(async () => {
      await Promise.resolve();
    });

    expect(recoverParticipant).toHaveBeenCalledTimes(1);
    expect(screen.queryByText('Игровая страница')).not.toBeInTheDocument();
    finish({ participantId: 'p1', sessionId: 's1', stateVersion: 3 });
    expect(await screen.findByText('Игровая страница')).toBeVisible();
    expect(recoverParticipant).toHaveBeenCalledTimes(1);
  });

  // Red when a 401 is accepted because a snapshot answers (the old rule): a wrong code would open the cookie's own game.
  it('FT-5 a wrong code with a live cookie shows the refusal and stays; a right one then goes to /player/play', async () => {
    const user = userEvent.setup();
    vi.mocked(getPlayerSnapshot).mockReset().mockResolvedValue(aPlayerSnapshot());
    vi.mocked(recoverParticipant).mockRejectedValueOnce(aProblem(401, 'RECOVERY_FAILED')).mockResolvedValueOnce({ participantId: 'p1', sessionId: 's1', stateVersion: 3 });
    renderRecover();
    await user.type(screen.getByLabelText(T.CODE), 'ABCD23');
    await user.type(screen.getByLabelText(T.RECOVERY_CODE), 'KMNP2345');

    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    expect(await screen.findByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.RECOVERY_FAILED);
    expect(screen.getByRole('heading', { level: 1, name: T.HEADING })).toBeVisible();
    expect(screen.queryByText('Игровая страница')).not.toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    expect(await screen.findByText('Игровая страница')).toBeVisible();
  });
});
