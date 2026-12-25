import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS as EN_ADMIN } from '@/constants/texts/en/adminTexts';
import { getPresentation, setPresentation } from '@/services/sessionService';
import { aProblem, aSessionOf, aSummary } from '@/test/adminBuilders';
import { adminWrapper, aScope, deferred } from '@/test/renderAdmin';
import type { AdminSessionSummaryDto, PresentationDto } from '@/types';

import { GuideRemotePanel } from './GuideRemotePanel';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/sessionService', () => ({ getPresentation: vi.fn(), setPresentation: vi.fn() }));

const EN = EN_ADMIN.GUIDE_REMOTE;
const LIVE = aSummary(aSessionOf(5, { id: 's1' }));
const at = (slideIndex: number | null, version: number): PresentationDto => ({ slideIndex, version });

beforeEach(() => {
  vi.mocked(setPresentation).mockReset();
  vi.mocked(getPresentation).mockReset();
  vi.mocked(getPresentation).mockResolvedValue(at(null, 1));
});

/** Renders the real panel (and its real hook) over a scope whose live session is `live`. */
function open(live: AdminSessionSummaryDto | null = LIVE) {
  const base = aScope().value;
  const scope = { ...base, sessions: { ...base.sessions, live } };
  const view = render(<GuideRemotePanel index={2} onIndexChange={vi.fn()} />, { wrapper: adminWrapper({ scope }) });
  const move = (to: number): void => { view.rerender(<GuideRemotePanel index={to} onIndexChange={vi.fn()} />); };
  return { unmount: view.unmount, move, panel: () => screen.getByTestId('guide-remote-panel') };
}

const status = () => screen.getByTestId('guide-remote-status');

/** Expects the status line `text` and no Cyrillic letter in the whole panel. */
function expectEnglish(text: string): void {
  expect(status()).toHaveTextContent(text);
  expect(screen.getByTestId('guide-remote-panel').textContent).not.toMatch(/\p{Script=Cyrillic}/u);
}

describe('GuideRemotePanel in English', () => {
  // Red when the `en` dictionary carries a Ukrainian string for any key of the block, or the panel reads the `uk` dictionary.
  it('F20 the panel shows the English texts of every view and no Cyrillic letter in any', async () => {
    const user = userEvent.setup();

    const none = open(null);
    expect(screen.getByText(EN.TITLE)).toBeInTheDocument();
    expectEnglish(EN.NONE);
    none.unmount();

    const read = deferred<PresentationDto>();
    vi.mocked(getPresentation).mockReturnValueOnce(read.promise);
    const first = open();
    expectEnglish(EN.LOADING);
    read.resolve(at(null, 1));
    await waitFor(() => { expect(first.panel()).toHaveAttribute('data-state', 'off'); });
    expectEnglish(EN.OFF);
    expect(first.panel()).toHaveTextContent(`${EN.SESSION} ABC234`);

    const answer = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(answer.promise);
    await user.click(screen.getByRole('button', { name: EN.TURN_ON }));
    await waitFor(() => { expectEnglish(EN.SENDING); });
    answer.resolve(at(2, 2));
    await waitFor(() => { expect(first.panel()).toHaveAttribute('data-state', 'on'); });
    expectEnglish(EN.ON);
    expect(screen.getByRole('button', { name: EN.TURN_OFF })).toBeInTheDocument();
    first.unmount();

    vi.mocked(getPresentation).mockResolvedValueOnce(at(null, 1)).mockResolvedValueOnce(at(6, 4));
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('STATE_VERSION_CONFLICT', 409));
    const conflicting = open();
    await user.click(await screen.findByRole('button', { name: EN.TURN_ON }));
    await waitFor(() => { expectEnglish(EN.CONFLICT); });
    conflicting.unmount();

    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('SESSION_FINISHED', 409));
    const ended = open();
    await user.click(await screen.findByRole('button', { name: EN.TURN_ON }));
    await waitFor(() => { expectEnglish(EN.ENDED); });
    ended.unmount();

    vi.mocked(getPresentation).mockResolvedValueOnce(at(2, 1));
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('RATE_LIMITED', 429));
    const stale = open();
    await waitFor(() => { expect(stale.panel()).toHaveAttribute('data-state', 'on'); });
    stale.move(3);
    await waitFor(() => { expectEnglish(EN.STALE); });
    stale.unmount();

    vi.mocked(getPresentation).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    open();
    expect(await screen.findByRole('button', { name: EN.RETRY })).toBeInTheDocument();
    expectEnglish(EN_ADMIN.PROBLEM.OTHER);
  });
});
