import { render, screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { beforeEach, describe, expect, it, vi } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { getPresentation, setPresentation } from '@/services/sessionService';
import { aProblem, aSessionOf, aSummary } from '@/test/adminBuilders';
import { adminWrapper, aScope, deferred } from '@/test/renderAdmin';
import type { AdminSessionSummaryDto, PresentationDto } from '@/types';

import { GuideRemotePanel } from './GuideRemotePanel';

vi.mock('@/services/sessionService', () => ({ getPresentation: vi.fn(), setPresentation: vi.fn() }));

const TEXTS = ADMIN_TEXTS.GUIDE_REMOTE;
const LIVE = aSummary(aSessionOf(5, { id: 's1' }));
const at = (slideIndex: number | null, version: number): PresentationDto => ({ slideIndex, version });

beforeEach(() => {
  vi.mocked(setPresentation).mockReset();
  vi.mocked(getPresentation).mockReset();
  vi.mocked(getPresentation).mockResolvedValue(at(null, 1));
});

/** Renders the real panel (and its real hook) over a scope whose live session is `live`. */
function open(live: AdminSessionSummaryDto | null = LIVE, index = 2) {
  const base = aScope().value;
  const scope = { ...base, sessions: { ...base.sessions, live } };
  const view = render(<GuideRemotePanel index={index} onIndexChange={vi.fn()} />, { wrapper: adminWrapper({ scope }) });
  const move = (to: number): void => { view.rerender(<GuideRemotePanel index={to} onIndexChange={vi.fn()} />); };
  return { unmount: view.unmount, move, panel: () => screen.getByTestId('guide-remote-panel') };
}

const status = () => screen.getByTestId('guide-remote-status');

describe('GuideRemotePanel', () => {
  // Red when TURN_ON and TURN_OFF swap, a state shows another text, a state has another data-state or a click does not reach the service.
  it('F19 each view shows its text, data-state and test ids; a click reaches the service', async () => {
    const user = userEvent.setup();

    // none: no live session, no button, no request
    const none = open(null);
    expect(none.panel()).toHaveAttribute('data-state', 'none');
    expect(status()).toHaveTextContent(TEXTS.NONE);
    expect(screen.getByText(TEXTS.TITLE)).toBeInTheDocument();
    expect(screen.queryByTestId('guide-remote-toggle')).not.toBeInTheDocument();
    expect(getPresentation).not.toHaveBeenCalled();
    none.unmount();

    // loading, then off with the session code
    const read = deferred<PresentationDto>();
    vi.mocked(getPresentation).mockReturnValueOnce(read.promise);
    const first = open();
    expect(first.panel()).toHaveAttribute('data-state', 'loading');
    expect(status()).toHaveTextContent(TEXTS.LOADING);
    read.resolve(at(null, 1));
    await waitFor(() => { expect(first.panel()).toHaveAttribute('data-state', 'off'); });
    expect(status()).toHaveTextContent(TEXTS.OFF);
    expect(within(first.panel()).getByText('ABC234')).toBeInTheDocument();
    expect(within(first.panel()).getByText(TEXTS.SESSION, { exact: false })).toBeInTheDocument();

    // a click sends; while sending the button is aria-disabled and the status says so; then on
    const answer = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(answer.promise);
    await user.click(screen.getByRole('button', { name: TEXTS.TURN_ON }));
    expect(setPresentation).toHaveBeenCalledWith('s1', { commandId: expect.any(String) as string, expectedStateVersion: 1, slideIndex: 2 });
    await waitFor(() => { expect(status()).toHaveTextContent(TEXTS.SENDING); });
    expect(screen.getByTestId('guide-remote-toggle')).toHaveAttribute('aria-disabled', 'true');
    answer.resolve(at(2, 2));
    await waitFor(() => { expect(first.panel()).toHaveAttribute('data-state', 'on'); });
    expect(status()).toHaveTextContent(TEXTS.ON);
    expect(screen.getByRole('button', { name: TEXTS.TURN_OFF })).toBeEnabled();
    expect(screen.queryByRole('button', { name: TEXTS.TURN_ON })).not.toBeInTheDocument();
    first.unmount();

    // a refused command: the error text and a retry that sends the command again
    vi.mocked(setPresentation).mockClear();
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('RATE_LIMITED', 429)).mockResolvedValueOnce(at(2, 2));
    const failing = open();
    await user.click(await screen.findByRole('button', { name: TEXTS.TURN_ON }));
    expect(await screen.findByRole('alert')).toHaveTextContent(ADMIN_TEXTS.PROBLEM.RATE_LIMITED(60));
    await user.click(screen.getByTestId('guide-remote-retry'));
    await waitFor(() => { expect(failing.panel()).toHaveAttribute('data-state', 'on'); });
    expect(setPresentation).toHaveBeenCalledTimes(2);
    expect(screen.queryByRole('alert')).not.toBeInTheDocument();
    failing.unmount();

    // conflict: the server's presentation is shown with the notice
    vi.mocked(getPresentation).mockResolvedValueOnce(at(null, 1)).mockResolvedValueOnce(at(6, 4));
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('STATE_VERSION_CONFLICT', 409));
    const conflicting = open();
    await user.click(await screen.findByRole('button', { name: TEXTS.TURN_ON }));
    await waitFor(() => { expect(status()).toHaveTextContent(TEXTS.CONFLICT); });
    expect(conflicting.panel()).toHaveAttribute('data-state', 'on');
    conflicting.unmount();

    // ended: the text and no button
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('SESSION_FINISHED', 409));
    const ended = open();
    await user.click(await screen.findByRole('button', { name: TEXTS.TURN_ON }));
    await waitFor(() => { expect(ended.panel()).toHaveAttribute('data-state', 'ended'); });
    expect(status()).toHaveTextContent(TEXTS.ENDED);
    expect(screen.queryByTestId('guide-remote-toggle')).not.toBeInTheDocument();
    ended.unmount();

    // a follow command that failed: the stale line, the error and the retry; never the line of the shown slide
    vi.mocked(getPresentation).mockResolvedValueOnce(at(2, 1));
    vi.mocked(setPresentation).mockRejectedValueOnce(aProblem('RATE_LIMITED', 429));
    const stale = open();
    await waitFor(() => { expect(stale.panel()).toHaveAttribute('data-state', 'on'); });
    stale.move(3);
    expect(await screen.findByRole('alert')).toHaveTextContent(ADMIN_TEXTS.PROBLEM.RATE_LIMITED(60));
    expect(status()).toHaveTextContent(TEXTS.STALE);
    expect(status()).not.toHaveTextContent(TEXTS.ON);
    stale.unmount();

    // failed read: the problem text and a retry that reads again
    vi.mocked(getPresentation).mockRejectedValueOnce(aProblem('INTERNAL_ERROR', 500));
    const unread = open();
    await waitFor(() => { expect(unread.panel()).toHaveAttribute('data-state', 'failed'); });
    expect(status()).toHaveTextContent(ADMIN_TEXTS.PROBLEM.OTHER);
    await user.click(screen.getByRole('button', { name: TEXTS.RETRY }));
    await waitFor(() => { expect(unread.panel()).toHaveAttribute('data-state', 'off'); });
  });

  // Red when the panel is a bare div, the toggle is `disabled` (focus lost) during a toggle, a follow command locks it, or `aria-busy` misses the follow.
  it('F36 the panel is a group named by TITLE; the toggle is aria-disabled, never disabled, during a toggle and untouched during a follow command; the group is aria-busy during both', async () => {
    const user = userEvent.setup();
    const toggle = deferred<PresentationDto>();
    vi.mocked(setPresentation).mockReturnValueOnce(toggle.promise);
    const off = open();
    expect(screen.getByRole('group', { name: TEXTS.TITLE })).toBe(off.panel());
    const button = await screen.findByRole('button', { name: TEXTS.TURN_ON });
    expect(button).not.toHaveAttribute('aria-disabled', 'true');
    expect(off.panel()).toHaveAttribute('aria-busy', 'false');
    await user.click(button);
    await waitFor(() => { expect(status()).toHaveTextContent(TEXTS.SENDING); });
    expect(off.panel()).toHaveAttribute('aria-busy', 'true');
    expect(screen.getByTestId('guide-remote-toggle')).toHaveAttribute('aria-disabled', 'true');
    expect(screen.getByTestId('guide-remote-toggle')).toBeEnabled();
    await user.click(screen.getByTestId('guide-remote-toggle'));
    expect(setPresentation).toHaveBeenCalledTimes(1);
    toggle.resolve(at(2, 2));
    await waitFor(() => { expect(off.panel()).toHaveAttribute('data-state', 'on'); });
    expect(off.panel()).toHaveAttribute('aria-busy', 'false');
    expect(screen.getByTestId('guide-remote-toggle')).not.toHaveAttribute('aria-disabled', 'true');
    off.unmount();

    const follow = deferred<PresentationDto>();
    vi.mocked(getPresentation).mockResolvedValueOnce(at(2, 1));
    vi.mocked(setPresentation).mockReturnValueOnce(follow.promise);
    const on = open();
    await waitFor(() => { expect(on.panel()).toHaveAttribute('data-state', 'on'); });
    on.move(3);
    await waitFor(() => { expect(setPresentation).toHaveBeenCalledTimes(2); });
    expect(on.panel()).toHaveAttribute('aria-busy', 'true');
    expect(status()).toHaveTextContent(TEXTS.ON);
    expect(screen.getByTestId('guide-remote-toggle')).not.toHaveAttribute('aria-disabled', 'true');
    follow.resolve(at(3, 2));
    await waitFor(() => { expect(on.panel()).toHaveAttribute('aria-busy', 'false'); });
    expect(status()).toHaveTextContent(TEXTS.ON);
    on.unmount();
  });
});
