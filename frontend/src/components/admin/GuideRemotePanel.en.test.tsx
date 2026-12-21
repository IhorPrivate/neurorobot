import { render, screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { getScreenSession } from '@/services/screenService';
import { setPresentation } from '@/services/sessionService';
import { aProblem, aSessionOf, aSummary } from '@/test/adminBuilders';
import { adminWrapper, aScope, deferred } from '@/test/renderAdmin';
import { aScreenSession } from '@/test/screenBuilders';
import type { AdminSessionSummaryDto, PresentationDto } from '@/types';

import { GuideRemotePanel } from './GuideRemotePanel';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
vi.mock('@/services/sessionService', () => ({ setPresentation: vi.fn() }));
vi.mock('@/services/screenService', () => ({ getScreenSession: vi.fn() }));

const LIVE = aSummary(aSessionOf(5, { id: 's1' }));
const at = (slideIndex: number | null, version: number): PresentationDto => ({ slideIndex, version });
const served = (presentation: PresentationDto) => aScreenSession('ACTIVE', { presentation });

beforeEach(() => {
  vi.mocked(setPresentation).mockReset();
  vi.mocked(getScreenSession).mockReset();
  vi.mocked(getScreenSession).mockResolvedValue(served(at(null, 1)));
});

/** Renders the real panel (and its real hook) over a scope whose live session is `live`. */
function open(live: AdminSessionSummaryDto | null = LIVE) {
  const base = aScope().value;
  const scope = { ...base, sessions: { ...base.sessions, live } };
  const view = render(<GuideRemotePanel index={2} onIndexChange={vi.fn()} />, { wrapper: adminWrapper({ scope }) });
  return { unmount: view.unmount, panel: () => screen.getByTestId('guide-remote-panel') };
}

const status = () => screen.getByTestId('guide-remote-status');

describe('GuideRemotePanel in English', () => {
  // Red when the `en` dictionary carries a Ukrainian string for any key of the block.
  it('F20 the panel shows the English texts of every view', async () => {
    const user = userEvent.setup();

    const none = open(null);
    expect(screen.getByText('Projector')).toBeInTheDocument();
    expect(status()).toHaveTextContent('No live session: slides on this device only.');
    none.unmount();

    const read = deferred<ReturnType<typeof served>>();
    vi.mocked(getScreenSession).mockReturnValueOnce(read.promise);
    const first = open();
    expect(status()).toHaveTextContent('Checking the projector…');
    read.resolve(served(at(null, 1)));
    await waitFor(() => { expect(first.panel()).toHaveAttribute('data-state', 'off'); });
    expect(status()).toHaveTextContent('The projector shows the lobby or the board.');
    expect(first.panel()).toHaveTextContent('Session ABC234');

    const answer = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(answer.promise);
    await user.click(screen.getByRole('button', { name: 'Show on the projector' }));
    await waitFor(() => { expect(status()).toHaveTextContent('Sending the slide…'); });
    answer.resolve(at(2, 2));
    await waitFor(() => { expect(first.panel()).toHaveAttribute('data-state', 'on'); });
    expect(status()).toHaveTextContent('The projector shows this slide.');
    expect(screen.getByRole('button', { name: 'Take off the projector' })).toBeInTheDocument();
    first.unmount();

    vi.mocked(getScreenSession).mockResolvedValueOnce(served(at(null, 1))).mockResolvedValueOnce(served(at(6, 4)));
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('STATE_VERSION_CONFLICT', 409));
    const conflicting = open();
    await user.click(await screen.findByRole('button', { name: 'Show on the projector' }));
    await waitFor(() => { expect(status()).toHaveTextContent('The projector was changed from another device: showing its slide.'); });
    conflicting.unmount();

    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('SESSION_FINISHED', 409));
    const ended = open();
    await user.click(await screen.findByRole('button', { name: 'Show on the projector' }));
    await waitFor(() => { expect(status()).toHaveTextContent('The session is over: the projector shows the results.'); });
    ended.unmount();

    vi.mocked(getScreenSession).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    open();
    expect(await screen.findByRole('button', { name: 'Retry' })).toBeInTheDocument();
  });
});
