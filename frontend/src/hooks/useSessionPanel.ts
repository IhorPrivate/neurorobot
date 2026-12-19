import { useState } from 'react';

import { PAUSE_MESSAGE_MAX } from '@/constants/admin';
import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { ROUTES } from '@/constants/routes';
import { useAdminContext } from '@/context/AdminContext';
import { useAdminScope } from '@/context/AdminScopeContext';
import { useConnectionStatus } from '@/hooks/useConnectionStatus';
import { useLessonTimer } from '@/hooks/useLessonTimer';
import { useSessionControl } from '@/hooks/useSessionControl';
import { useWorlds } from '@/hooks/useWorlds';
import type { AdminDashboard, SessionSnapshot, WorldSummaryDto } from '@/types';
import { isUnauthorised, problemText } from '@/utils/adminProblems';
import { pupilJoinUrl } from '@/utils/joinLink';
import { LANGUAGE, withLanguage } from '@/utils/language';
import { formatClock, lessonClock } from '@/utils/lessonClock';
import { type ControlKind, controlStates } from '@/utils/sessionControls';

const P = ADMIN_TEXTS.PANEL;
const C = ADMIN_TEXTS.CONTROLS;
const K = ADMIN_TEXTS.CONFIRM;

/** One world of the create form. */
export interface WorldOptionView {
  id: string;
  title: string;
  description: string;
  levels: string;
}

/** Props of the create form. */
export interface CreateFormView {
  options: readonly WorldOptionView[];
  selectedId: string;
  onSelect: (id: string) => void;
  onSubmit: () => void;
  pending: boolean;
  /** Why the button is off (no world yet), or null. */
  disabledReason: string | null;
  error: string | null;
}

/** Props of the lesson timer. */
export interface TimerView {
  elapsed: string;
  remaining: string;
  overtime: boolean;
  warning: boolean;
  phase: string | null;
  paused: boolean;
}

/** One button of the controls. */
export interface ControlItemView {
  id: ControlKind;
  label: string;
  variant: 'primary' | 'secondary' | 'danger';
  disabledReason: string | null;
  onClick: () => void;
}

/** Props of the controls. */
export interface ControlsView {
  items: readonly ControlItemView[];
  /** Message field of the pause; null when no pause can be started. */
  pauseMessage: { value: string; max: number; onChange: (value: string) => void } | null;
  /** Result of the last command as text (error), announced politely. */
  result: string | null;
  /** Text of the pause the session is in, or null. */
  pauseNotice: string | null;
}

/** Props of the join panel. */
export interface JoinView {
  code: string;
  joinUrl: string;
  /** The once-shown projector link, or null. */
  screenUrl: string | null;
  onHideScreen: () => void;
  rotate: ControlItemView;
}

/** Props of the confirm dialog. */
export interface ConfirmView {
  open: boolean;
  title: string;
  text: string;
  pending: boolean;
  onConfirm: () => void;
  onCancel: () => void;
}

/** The state of the session panel as the component renders it. */
export type PanelView =
  | { kind: 'loading' }
  | { kind: 'error'; message: string; onRetry: (() => void) | null }
  | { kind: 'none'; form: CreateFormView; notice: string | null }
  | { kind: 'ended'; status: string; leaderboardPath: string; form: CreateFormView }
  | {
      kind: 'live';
      status: string;
      code: string;
      timer: TimerView;
      controls: ControlsView;
      join: JoinView;
      confirm: ConfirmView;
    };

/** Result of `useSessionPanel`. */
export interface UseSessionPanelResult {
  view: PanelView;
}

const NO_CONFIRM = { title: '', text: '' } as const;

/** Title and text of the confirm dialog of a command, or null when the command needs none. */
function confirmTexts(kind: ControlKind | null): { title: string; text: string } | null {
  switch (kind) {
    case 'finish':
      return { title: K.FINISH_TITLE, text: K.FINISH_TEXT };
    case 'cancel':
      return { title: K.CANCEL_TITLE, text: K.CANCEL_TEXT };
    case 'unlock':
      return { title: K.UNLOCK_TITLE, text: K.UNLOCK_TEXT };
    case 'rotate':
      return { title: K.ROTATE_TITLE, text: K.ROTATE_TEXT };
    case 'start':
    case 'pause':
    case 'resume':
    case null:
      return null;
  }
}

/** `worldKey@worldVersion`, the id of an option. */
function worldId(world: WorldSummaryDto): string {
  return `${world.worldKey}@${world.worldVersion}`;
}

/** Status line of a live session: the stage name from the world, and the pause. */
function statusLine(session: SessionSnapshot, dashboard: AdminDashboard): string {
  if (session.status === 'LOBBY') return P.STATUS_LOBBY;
  const level = dashboard.world.levels.find((item) => item.stageNo === session.stage);
  const stage = level?.name ?? ADMIN_BOARD_TEXTS.TABLE.STAGE(session.stage);
  const line = P.STATUS_ACTIVE(stage);
  return session.paused ? `${line} · ${P.STATUS_PAUSED}` : line;
}

/** Button of a command: label, tone and the reason it is off. */
const BUTTONS: Record<ControlKind, { label: string; variant: ControlItemView['variant'] }> = {
  start: { label: C.START, variant: 'primary' },
  pause: { label: C.PAUSE, variant: 'secondary' },
  resume: { label: C.RESUME, variant: 'primary' },
  unlock: { label: C.UNLOCK, variant: 'secondary' },
  finish: { label: C.FINISH, variant: 'danger' },
  cancel: { label: C.CANCEL, variant: 'secondary' },
  rotate: { label: ADMIN_TEXTS.JOIN.ROTATE, variant: 'secondary' },
};

/** Commands shown for a session, in order. */
function shownKinds(session: SessionSnapshot): readonly ControlKind[] {
  if (session.status === 'LOBBY') return ['start', 'cancel'];
  return [session.paused ? 'resume' : 'pause', 'unlock', 'finish', 'cancel'];
}

/**
 * Use case of the session panel on the home page: which of its five states shows (loading, error,
 * no session, live, ended), the create form, the commands with their confirm dialogs, the lesson
 * timer and the join panel.
 *
 * @returns the view to render
 */
export function useSessionPanel(): UseSessionPanelResult {
  const { sessions, sessionId, screenLink, setScreenLink } = useAdminScope();
  const { dashboard, error, refresh, dispatch } = useAdminContext();
  const { status } = useConnectionStatus();
  const { worlds, loading: worldsLoading, failed: worldsFailed } = useWorlds();
  const control = useSessionControl(sessionId ?? '');
  const timer = useLessonTimer();
  const [pickedId, setPickedId] = useState<string | null>(null);
  const [pauseText, setPauseText] = useState('');
  const [confirming, setConfirming] = useState<ControlKind | null>(null);
  const [result, setResult] = useState<string | null>(null);
  const [createError, setCreateError] = useState<string | null>(null);

  const options: WorldOptionView[] = worlds.map((world) => ({
    id: worldId(world),
    title: world.title,
    description: world.description,
    levels: P.LEVELS(world.levels.map((level) => level.name)),
  }));
  const selected = worlds.find((world) => worldId(world) === pickedId) ?? worlds[0];

  const create = (): void => {
    if (selected === undefined) return;
    setCreateError(null);
    sessions.create(selected.worldKey, selected.worldVersion).then(
      (answer) => {
        setScreenLink({ sessionId: answer.session.id, screenUrl: answer.screenUrl, screenToken: answer.screenToken });
      },
      (failure: unknown) => {
        setCreateError(problemText(failure));
        if (isUnauthorised(failure)) dispatch({ type: 'me/loaded', admin: null });
      },
    );
  };
  const form: CreateFormView = {
    options,
    selectedId: selected === undefined ? '' : worldId(selected),
    onSelect: setPickedId,
    onSubmit: create,
    pending: sessions.pending,
    disabledReason: selected !== undefined ? null : worldsLoading ? P.LOADING_WORLDS : worldsFailed ? P.WORLDS_FAILED : P.NO_WORLDS,
    error: createError,
  };

  if (sessions.loading) return { view: { kind: 'loading' } };
  if (sessions.error !== null && sessionId === null) return { view: { kind: 'error', message: problemText(sessions.error), onRetry: null } };
  // The newest session was cancelled (by the teacher or by expiry): say so above the form.
  const notice = sessions.sessions[0]?.session.status === 'CANCELLED' ? P.STATUS_CANCELLED : null;
  if (sessionId === null) return { view: { kind: 'none', form, notice } };
  if (dashboard === null) {
    if (error !== null) return { view: { kind: 'error', message: problemText(error), onRetry: () => void refresh() } };
    return { view: { kind: 'loading' } };
  }
  const { session } = dashboard;
  if (session.status === 'FINISHED') {
    return { view: { kind: 'ended', status: P.STATUS_FINISHED, leaderboardPath: ROUTES.ADMIN_LEADERBOARD, form } };
  }
  if (session.status === 'CANCELLED') return { view: { kind: 'none', form, notice: P.STATUS_CANCELLED } };

  const states = controlStates(session, status, control.pending);
  const run = (kind: ControlKind): void => {
    setConfirming(null);
    setResult(null);
    const done = kind === 'rotate'
      ? control.rotateScreen().then((answer) => {
          setScreenLink({ sessionId: answer.sessionId, screenUrl: answer.screenUrl, screenToken: answer.screenToken });
        })
      : kind === 'pause'
        ? control.pause(pauseText)
        : control[kind]();
    done.catch((failure: unknown) => {
      setResult(problemText(failure));
    });
  };
  const request = (kind: ControlKind): void => {
    if (confirmTexts(kind) === null) run(kind);
    else setConfirming(kind);
  };
  const item = (kind: ControlKind): ControlItemView => ({
    id: kind,
    ...BUTTONS[kind],
    disabledReason: states[kind].reason,
    onClick: () => {
      request(kind);
    },
  });

  const kinds = shownKinds(session);
  const clock = lessonClock({ elapsedMs: timer.elapsedMs, plannedMs: dashboard.timer.plannedDurationMs });
  const dialog = confirmTexts(confirming) ?? NO_CONFIRM;
  const pauseShown = kinds.includes('pause');

  return {
    view: {
      kind: 'live',
      status: statusLine(session, dashboard),
      code: session.code,
      timer: {
        elapsed: formatClock(clock.elapsedMs),
        remaining: formatClock(clock.remainingMs),
        overtime: clock.overtime && session.status === 'ACTIVE',
        warning: clock.warning,
        phase: session.status === 'ACTIVE' ? (clock.phase?.title ?? null) : null,
        paused: timer.paused,
      },
      controls: {
        items: kinds.map(item),
        pauseMessage: pauseShown
          ? { value: pauseText, max: PAUSE_MESSAGE_MAX, onChange: setPauseText }
          : null,
        result,
        pauseNotice: session.paused ? (session.pauseMessage ?? P.PAUSE_NOTICE) : null,
      },
      join: {
        code: session.code,
        joinUrl: pupilJoinUrl(dashboard.joinUrl),
        screenUrl: screenLink === null ? null : withLanguage(screenLink.screenUrl, LANGUAGE),
        onHideScreen: () => {
          setScreenLink(null);
        },
        rotate: item('rotate'),
      },
      confirm: {
        open: confirming !== null,
        title: dialog.title,
        text: dialog.text,
        pending: control.pending,
        onConfirm: () => {
          if (confirming !== null) run(confirming);
        },
        onCancel: () => {
          setConfirming(null);
        },
      },
    },
  };
}
