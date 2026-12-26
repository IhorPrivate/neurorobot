import { ADMIN_TEXTS } from '@/constants/adminTexts';

/** Timings, limits and lesson phases of the teacher's panel (feature 14 plan, sections 3 and 8). */

/** Delay of the one automatic retry of a command after a network error. */
export const COMMAND_RETRY_DELAY_MS = 1000;
/** Delay of the analytics load after an event that changes the totals. */
export const ANALYTICS_REFRESH_MS = 3000;
/** Delay of the fallback dashboard load when the socket is not online after mount. */
export const SOCKET_FALLBACK_MS = 4000;
/** Tick of the lesson timer. */
export const TIMER_TICK_MS = 1000;
/** The timer warns when less than this is left. */
export const LESSON_WARNING_MS = 180_000;
/** Lesson length the phase minutes of spec 4 refer to. */
export const LESSON_BASE_MS = 1_800_000;
/** Levels the 30-minute plan of the specification covers; above it the timer shows no total. */
export const LESSON_PLAN_LEVELS = 2;
/** Longest pause message. */
export const PAUSE_MESSAGE_MAX = 200;

/** Length limits of the login form fields. */
export const LOGIN_LIMITS = {
  USERNAME_MIN: 3,
  USERNAME_MAX: 80,
  PASSWORD_MIN: 8,
  PASSWORD_MAX: 200,
} as const;

/** One phase of the lesson: the minute it starts at (of 30) and its title. */
export interface LessonPhaseDef {
  startMinute: number;
  title: string;
}

/** The six phases of the lesson (spec 4). */
export const LESSON_PHASES: readonly LessonPhaseDef[] = [
  { startMinute: 0, title: ADMIN_TEXTS.TIMER.PHASES.CONNECT },
  { startMinute: 3, title: ADMIN_TEXTS.TIMER.PHASES.INTRO },
  { startMinute: 8, title: ADMIN_TEXTS.TIMER.PHASES.STAGE_1 },
  { startMinute: 15, title: ADMIN_TEXTS.TIMER.PHASES.REVIEW },
  { startMinute: 19, title: ADMIN_TEXTS.TIMER.PHASES.STAGE_2 },
  { startMinute: 27, title: ADMIN_TEXTS.TIMER.PHASES.FINAL },
];
