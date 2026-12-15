import { render, screen, within } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getPlayerSnapshot, lookupSessionByCode } from '@/services/participantService';
import { aProblem } from '@/test/playerBuilders';
import type { SessionLookupResponse } from '@/types';

import { JoinPage } from './JoinPage';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/participantService');

const LOOKUP: SessionLookupResponse = {
  code: 'ABCD23',
  status: 'LOBBY',
  joinable: true,
  worldTitle: 'Robotics',
  participantCount: 4,
  maxParticipants: 30,
  avatarOptions: {
    bodyColors: ['SKY', 'TEAL', 'MINT', 'VIOLET', 'AMBER', 'CORAL'],
    eyeStyles: ['ROUND', 'OVAL', 'VISOR', 'PIXEL'],
    details: ['NONE', 'ANTENNA', 'STRIPES', 'BOLTS'],
  },
};

beforeEach(() => {
  vi.mocked(getPlayerSnapshot).mockReset().mockRejectedValue(aProblem(401, 'UNAUTHENTICATED'));
  vi.mocked(lookupSessionByCode).mockResolvedValue(LOOKUP);
});

describe('JoinPage in English', () => {
  // Red when a heading or label of the page is hard-coded in Ukrainian: the page would show it in a language the pupil did not choose.
  it('P01e the heading is «Join the game», the button «Join», the labels «Nickname» and «Robot name»; no Ukrainian letter outside the switch', async () => {
    render(
      <MemoryRouter initialEntries={['/player/join?code=ABCD23']}>
        <Routes>
          <Route path="/player/join" element={<JoinPage />} />
        </Routes>
      </MemoryRouter>,
    );

    expect(screen.getByRole('heading', { level: 1, name: 'Join the game' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Join' })).toBeInTheDocument();
    expect(screen.getByLabelText('Nickname')).toBeInTheDocument();
    expect(screen.getByLabelText('Robot name')).toBeInTheDocument();
    expect(await screen.findByText(/Robotics: 4 of 30 players/)).toBeVisible();

    const page = screen.getByRole('main').cloneNode(true) as HTMLElement;
    within(page).getByTestId('language-switch').remove();
    expect(page.textContent).not.toMatch(/[а-яіїєґ]/i);
  });
});
