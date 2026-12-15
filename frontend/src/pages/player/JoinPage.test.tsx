import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { COMMAND_TEXTS, PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { getPlayerSnapshot, joinSession, lookupSessionByCode } from '@/services/participantService';
import { aPlayerSnapshot, aProblem } from '@/test/playerBuilders';
import type { SessionLookupResponse } from '@/types';

import { JoinPage } from './JoinPage';

vi.mock('@/services/participantService');

const T = SHELL_TEXTS.JOIN;
const LOOKUP: SessionLookupResponse = {
  code: 'ABCD23',
  status: 'LOBBY',
  joinable: true,
  worldTitle: 'Робот-дослідник',
  participantCount: 4,
  maxParticipants: 30,
  avatarOptions: {
    bodyColors: ['SKY', 'TEAL', 'MINT', 'VIOLET', 'AMBER', 'CORAL'],
    eyeStyles: ['ROUND', 'OVAL', 'VISOR', 'PIXEL'],
    details: ['NONE', 'ANTENNA', 'STRIPES', 'BOLTS'],
  },
};
const JOINED = { participantId: 'p1', sessionId: 's1', recoveryCode: 'KMNP-2345', stateVersion: 1 };

/** The join page at `url`, with a stand-in for the play page it leads to. */
function renderJoin(url = '/player/join?code=ABCD23') {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path="/player/join" element={<JoinPage />} />
        <Route path="/player/play" element={<p>Ігрова сторінка</p>} />
        <Route path="/player/recover" element={<p>Повернення</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

/** Types into the three text fields and presses the join button. */
async function fillAndJoin(user: ReturnType<typeof userEvent.setup>, alias = 'Мишеня', robot = 'Робик'): Promise<void> {
  await user.type(screen.getByLabelText(T.ALIAS), alias);
  await user.type(screen.getByLabelText(T.ROBOT_NAME), robot);
  await user.click(screen.getByRole('button', { name: T.SUBMIT }));
}

beforeEach(() => {
  // No cookie unless a row says otherwise: the page reads the snapshot once (R1-12).
  vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
  vi.mocked(lookupSessionByCode).mockResolvedValue(LOOKUP);
});

afterEach(() => {
  vi.useRealTimers();
});

describe('JoinPage', () => {
  // Red when the lookup is sent before the code is complete: a typo would hit the API on every keystroke.
  it('T32 prefills ?code=ABCD23, shows the world title and head count of the lookup and the real-name warning; an invalid alias shows its field error and sends no request', async () => {
    const user = userEvent.setup();
    const view = renderJoin();

    expect(screen.getByRole('heading', { level: 1, name: T.HEADING })).toBeInTheDocument();
    expect(screen.getByLabelText(T.CODE)).toHaveValue('ABCD23');
    expect(screen.getByText(T.REAL_NAME_WARNING)).toBeVisible();
    expect(await screen.findByText('Робот-дослідник: 4 з 30 гравців')).toBeVisible();
    expect(lookupSessionByCode).toHaveBeenCalledExactlyOnceWith('ABCD23');

    await user.type(screen.getByLabelText(T.ALIAS), 'a');
    await user.type(screen.getByLabelText(T.ROBOT_NAME), 'Робик');
    await user.click(screen.getByRole('button', { name: T.SUBMIT }));
    expect(screen.getByLabelText(T.ALIAS)).toHaveAccessibleDescription(T.ALIAS_INVALID);
    expect(joinSession).not.toHaveBeenCalled();

    // the lookup waits for a complete code
    view.unmount();
    vi.mocked(lookupSessionByCode).mockClear();
    renderJoin('/player/join');
    await user.type(screen.getByLabelText(T.CODE), 'abcd2');
    expect(lookupSessionByCode).not.toHaveBeenCalled();
    await user.type(screen.getByLabelText(T.CODE), '3');
    await waitFor(() => {
      expect(lookupSessionByCode).toHaveBeenCalledExactlyOnceWith('ABCD23');
    });
  });

  // Red when the default avatar is sent instead of the customizer's choice.
  it("T33 the customizer's choice changes the preview and goes into the join body", async () => {
    vi.mocked(joinSession).mockResolvedValue(JOINED);
    const user = userEvent.setup();
    renderJoin();
    await screen.findByText(/4 з 30/);
    const preview = within(screen.getByRole('group', { name: T.ROBOT_PREVIEW }));

    expect(preview.getByRole('img')).toHaveAttribute('data-body', 'SKY');
    await user.click(screen.getByRole('radio', { name: 'Кораловий' }));
    await user.click(screen.getByRole('radio', { name: 'Візор' }));
    await user.click(screen.getByRole('radio', { name: 'Болти' }));
    await user.type(screen.getByLabelText(T.ROBOT_NAME), 'Робик');
    expect(preview.getByRole('img', { name: /Робик/ })).toHaveAttribute('data-body', 'CORAL');
    await user.type(screen.getByLabelText(T.ALIAS), 'Мишеня');
    await user.click(screen.getByRole('button', { name: T.SUBMIT }));

    await waitFor(() => {
      expect(joinSession).toHaveBeenCalledTimes(1);
    });
    expect(vi.mocked(joinSession).mock.calls[0]?.[0]).toMatchObject({
      sessionCode: 'ABCD23',
      alias: 'Мишеня',
      robotName: 'Робик',
      avatar: { bodyColor: 'CORAL', eyeStyle: 'VISOR', detail: 'BOLTS' },
    });
  });

  // Red when every refusal is shown at the alias field: a closed session would blame the nickname.
  it('T34 ALIAS_TAKEN shows its text at the alias field; SESSION_NOT_JOINABLE shows the page text, not at the alias', async () => {
    const user = userEvent.setup();
    vi.mocked(joinSession).mockRejectedValueOnce(aProblem(409, 'ALIAS_TAKEN'));
    const first = renderJoin();
    await screen.findByText(/4 з 30/);

    await fillAndJoin(user);

    await waitFor(() => {
      expect(screen.getByLabelText(T.ALIAS)).toHaveAccessibleDescription(PROBLEM_TEXTS.ALIAS_TAKEN);
    });
    expect(screen.getByLabelText(T.CODE)).not.toHaveAccessibleDescription(PROBLEM_TEXTS.ALIAS_TAKEN);
    first.unmount();

    vi.mocked(joinSession).mockRejectedValueOnce(aProblem(409, 'SESSION_NOT_JOINABLE'));
    renderJoin();
    await screen.findByText(/4 з 30/);
    await fillAndJoin(user);

    await waitFor(() => {
      expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(PROBLEM_TEXTS.SESSION_NOT_JOINABLE);
    });
    expect(screen.getByLabelText(T.ALIAS)).toHaveAccessibleDescription('');
  });

  // Red when a retry makes a new commandId: the server would count the join twice.
  it('T35 a network error then success: both requests carry the same commandId; the recovery code is shown; "Почати" goes to /player/play', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.mocked(joinSession).mockRejectedValueOnce(new Error('Network Error')).mockResolvedValueOnce(JOINED);
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    renderJoin();
    await screen.findByText(/4 з 30/);

    await fillAndJoin(user);
    await vi.advanceTimersByTimeAsync(1100);

    expect(await screen.findByText('KMNP-2345')).toBeVisible();
    expect(screen.getByRole('heading', { name: SHELL_TEXTS.RECOVERY.HEADING })).toBeVisible();
    expect(joinSession).toHaveBeenCalledTimes(2);
    const ids = vi.mocked(joinSession).mock.calls.map(([body]) => body.commandId);
    expect(ids[0]).toBe(ids[1]);
    expect(ids[0]).toMatch(/^[0-9a-f-]{36}$/);

    await user.click(screen.getByRole('button', { name: SHELL_TEXTS.RECOVERY.START }));
    expect(await screen.findByText('Ігрова сторінка')).toBeVisible();
  });

  // Red when every lookup error is shown: a flaky network would tell the pupil that the code is wrong.
  it('T93 a code the lookup refuses (SESSION_NOT_FOUND) shows its text at the code field; a failed lookup without an answer shows nothing', async () => {
    vi.mocked(lookupSessionByCode).mockRejectedValueOnce(aProblem(404, 'SESSION_NOT_FOUND'));
    const first = renderJoin();

    await waitFor(() => {
      expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(PROBLEM_TEXTS.SESSION_NOT_FOUND);
    });
    first.unmount();

    vi.mocked(lookupSessionByCode).mockRejectedValueOnce(new Error('Network Error'));
    renderJoin();
    await waitFor(() => {
      expect(lookupSessionByCode).toHaveBeenCalledTimes(2);
    });
    await new Promise((resolve) => setTimeout(resolve, 20));
    expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(T.CODE_HINT);
  });

  // Red when the `cancelled` check is dropped: the answer for the old code would overwrite the new one.
  it('T94 a lookup that answers after the code changed is ignored', async () => {
    const user = userEvent.setup();
    const resolvers: Array<(value: SessionLookupResponse) => void> = [];
    vi.mocked(lookupSessionByCode).mockImplementation(() => new Promise((resolve) => { resolvers.push(resolve); }));
    renderJoin('/player/join');
    await user.type(screen.getByLabelText(T.CODE), 'ABCD23');
    await user.clear(screen.getByLabelText(T.CODE));
    await user.type(screen.getByLabelText(T.CODE), 'WXYZ23');
    await waitFor(() => {
      expect(resolvers).toHaveLength(2);
    });

    resolvers[1]?.({ ...LOOKUP, worldTitle: 'Новий світ' });
    expect(await screen.findByText(/Новий світ/)).toBeVisible();
    resolvers[0]?.({ ...LOOKUP, worldTitle: 'Старий світ' });
    await new Promise((resolve) => setTimeout(resolve, 20));

    expect(screen.queryByText(/Старий світ/)).not.toBeInTheDocument();
    expect(screen.getByText(/Новий світ/)).toBeVisible();
  });

  // Red when a session that is not joinable still gets the join request.
  it('T96 an incomplete code and a session that is not joinable show their texts and send no join', async () => {
    const user = userEvent.setup();
    const first = renderJoin('/player/join');
    await fillAndJoin(user);
    expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(T.CODE_INVALID);
    first.unmount();

    vi.mocked(lookupSessionByCode).mockResolvedValue({ ...LOOKUP, joinable: false });
    renderJoin();
    await waitFor(() => {
      expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(T.NOT_JOINABLE);
    });
    await fillAndJoin(user);

    expect(screen.getByLabelText(T.CODE)).toHaveAccessibleDescription(T.NOT_JOINABLE);
    expect(joinSession).not.toHaveBeenCalled();
  });

  // Red when a network failure shows nothing: the pupil would not know whether the join happened.
  it('T97 a network error after the resends shows the network text as an alert', async () => {
    vi.useFakeTimers({ shouldAdvanceTime: true });
    vi.mocked(joinSession).mockRejectedValue(new Error('Network Error'));
    const user = userEvent.setup({ advanceTimers: vi.advanceTimersByTime });
    renderJoin();
    await screen.findByText(/4 з 30/);

    await fillAndJoin(user);
    await vi.advanceTimersByTimeAsync(5000);

    expect(await screen.findByRole('alert')).toHaveTextContent(COMMAND_TEXTS.NETWORK);
    expect(joinSession).toHaveBeenCalledTimes(3);
  });

  // Red when the session's `avatarOptions` are ignored: a pupil could pick a colour the session does not offer.
  it('T98 the customizer offers only the avatar options of the session, all of them when the lists are empty', async () => {
    vi.mocked(lookupSessionByCode).mockResolvedValue({ ...LOOKUP, avatarOptions: { bodyColors: ['TEAL', 'CORAL'], eyeStyles: ['ROUND'], details: ['NONE'] } });
    const first = renderJoin();
    await screen.findByText(/4 з 30/);

    expect(screen.getAllByRole('radio').map((r) => r.getAttribute('value'))).toEqual(['TEAL', 'CORAL', 'ROUND', 'NONE']);
    first.unmount();

    vi.mocked(lookupSessionByCode).mockResolvedValue({ ...LOOKUP, avatarOptions: { bodyColors: [], eyeStyles: [], details: [] } });
    renderJoin();
    await waitFor(() => {
      expect(screen.getAllByRole('radio')).toHaveLength(14);
    });
  });

  // Red when "Продовжити гру" is offered after a failed read: a pupil without a cookie would be sent to a 401 page.
  it('T139 a snapshot answering 200 offers "Ти вже в грі як {alias}." and "Продовжити гру"; 401 or a network error shows only the form', async () => {
    const user = userEvent.setup();
    const snapshot = aPlayerSnapshot();
    vi.mocked(getPlayerSnapshot).mockResolvedValue(snapshot);
    const first = renderJoin();

    const line = await screen.findByText(SHELL_TEXTS.JOIN.CONTINUE_LINE(snapshot.participant.alias));
    expect(line).toBeVisible();
    await user.click(screen.getByRole('button', { name: SHELL_TEXTS.JOIN.CONTINUE }));
    expect(await screen.findByText('Ігрова сторінка')).toBeVisible();
    first.unmount();

    for (const failure of [aProblem(401, 'UNAUTHENTICATED'), new Error('Network Error')]) {
      vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(failure);
      const view = renderJoin();
      expect(await screen.findByLabelText(T.ALIAS)).toBeVisible();
      await waitFor(() => {
        expect(getPlayerSnapshot).toHaveBeenCalled();
      });
      expect(screen.queryByRole('button', { name: SHELL_TEXTS.JOIN.CONTINUE })).not.toBeInTheDocument();
      view.unmount();
    }
  });

  // Red when the switch is removed from `JoinPage`: a pupil on the first page could not change the language.
  it('C03 the switch is present on the join page', async () => {
    renderJoin();

    await screen.findByText(/4 з 30/);
    expect(screen.getByTestId('language-switch')).toBeVisible();
  });
});
