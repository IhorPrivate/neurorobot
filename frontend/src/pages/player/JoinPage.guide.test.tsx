import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import * as enPlayer from '@/constants/texts/en/playerTexts';
import { getPlayerSnapshot, joinSession, lookupSessionByCode } from '@/services/participantService';
import { aProblem } from '@/test/playerBuilders';
import type { SessionLookupResponse } from '@/types';

import { JoinPage } from './JoinPage';

vi.mock('@/services/participantService');

const URL = '/player/join?code=ABCD23';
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

/** Stand-in for the guide: shows the router state it was opened with. */
function GuideProbe(): ReactElement {
  const location = useLocation();
  return <p data-testid="guide-probe">{JSON.stringify(location.state)}</p>;
}

/** The join page at `url`, with a stand-in for the guide. */
function renderJoin(url = URL, Page: () => ReactElement = JoinPage) {
  return render(
    <MemoryRouter initialEntries={[url]}>
      <Routes>
        <Route path={ROUTES.PLAYER_JOIN} element={<Page />} />
        <Route path={ROUTES.GUIDE} element={<GuideProbe />} />
      </Routes>
    </MemoryRouter>,
  );
}

beforeEach(() => {
  vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
  vi.mocked(lookupSessionByCode).mockResolvedValue(LOOKUP);
});

describe('JoinPage guide link', () => {
  // Red when the link is removed from the page, its target changes, the state does not carry the path with the code (the pupil would lose it), or the text is hard-coded in Ukrainian.
  it('P09 the form step has «Як грати» to /guide; a click passes state.from with the code; the recovery step has no such link; English «How to play»', async () => {
    vi.mocked(joinSession).mockResolvedValue(JOINED);
    const user = userEvent.setup();
    const view = renderJoin();
    await screen.findByText(/4 з 30/);

    const link = screen.getByRole('link', { name: SHELL_TEXTS.GUIDE_LINK });
    expect(link).toHaveAttribute('href', ROUTES.GUIDE);
    await user.click(link);
    expect(screen.getByTestId('guide-probe')).toHaveTextContent(JSON.stringify({ from: URL }));
    view.unmount();

    const view2 = renderJoin();
    await screen.findByText(/4 з 30/);
    await user.type(screen.getByLabelText(SHELL_TEXTS.JOIN.ALIAS), 'Мишеня');
    await user.type(screen.getByLabelText(SHELL_TEXTS.JOIN.ROBOT_NAME), 'Робик');
    await user.click(screen.getByRole('button', { name: SHELL_TEXTS.JOIN.SUBMIT }));
    expect(await screen.findByText(JOINED.recoveryCode)).toBeVisible();
    expect(screen.queryByRole('link', { name: SHELL_TEXTS.GUIDE_LINK })).not.toBeInTheDocument();
    view2.unmount();

    // English: the same page in the English dictionary
    vi.resetModules();
    vi.doMock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
    try {
      const fresh = await import('./JoinPage');
      renderJoin(URL, fresh.JoinPage);
      expect(await screen.findByRole('link', { name: enPlayer.SHELL_TEXTS.GUIDE_LINK })).toHaveAttribute('href', ROUTES.GUIDE);
    } finally {
      vi.doUnmock('@/utils/language');
      vi.resetModules();
    }
  });
});
