import type { AvatarDto, ModelOrigin, ProblemCode } from '@/types';

/*
 * English texts of the player application (feature 19). Kind and without a punishing tone
 * (specification 14.2). Same keys as `../uk/playerTexts`; the glossary of the feature plan is binding.
 */

/** What the pupil reads for each problem code of the contract; the code decides, never the server text. */
export const PROBLEM_TEXTS: Record<ProblemCode, string> = {
  VALIDATION_FAILED: 'Check what you entered and try again.',
  MALFORMED_REQUEST: 'That did not go through. Please try again.',
  UNAUTHENTICATED: 'Please join the game again.',
  INVALID_CREDENTIALS: 'Those details did not match.',
  RECOVERY_FAILED: 'That recovery code did not work. Check the lesson code and the recovery code.',
  SCREEN_TOKEN_INVALID: 'This projector link no longer works.',
  FORBIDDEN: 'This action is not available right now.',
  CSRF_INVALID: 'This page is out of date. Refresh it and try again.',
  SESSION_NOT_FOUND: 'No lesson with this code was found. Check the code.',
  PARTICIPANT_NOT_FOUND: 'We could not find your robot in this lesson.',
  MODEL_NOT_FOUND: 'There is no such version of the neural network.',
  ATTEMPT_NOT_FOUND: 'There is no such attempt.',
  TRAINING_JOB_NOT_FOUND: 'There is no such training.',
  WORLD_NOT_FOUND: 'The game world was not found.',
  STATE_VERSION_CONFLICT: 'The data has changed. Have a look at the new state and try again.',
  COMMAND_ID_REUSED: 'The data has changed. Have a look at the new state and try again.',
  ILLEGAL_TRANSITION: 'You cannot do that right now.',
  ACTIVE_SESSION_EXISTS: 'A lesson is already running.',
  ALIAS_TAKEN: 'This nickname is already taken. Think of another one.',
  SESSION_NOT_JOINABLE: 'You cannot join this lesson right now.',
  SESSION_NOT_IN_LOBBY: 'The lesson has already started.',
  SESSION_NOT_ACTIVE: 'The lesson has not started yet.',
  SESSION_PAUSED: 'Paused: waiting for the teacher.',
  SESSION_FINISHED: 'The lesson is over.',
  STAGE_NOT_OPEN: 'This level is closed right now.',
  ATTEMPT_RUNNING: 'The robot is still moving. Wait for the scored run to end.',
  TRAINING_ACTIVE: 'The robot is still learning. Wait for the training to end.',
  ATTEMPT_LIMIT_REACHED: 'No scored runs are left on this level.',
  NO_MODEL: 'The robot has no neural network yet.',
  INSUFFICIENT_BALANCE: 'Not enough development points.',
  ARCHITECTURE_NOT_ALLOWED: 'You cannot choose this architecture on this level.',
  WEIGHT_NOT_EDITABLE: 'You cannot change weights on this level.',
  WEIGHT_INDEX_OUT_OF_RANGE: 'There is no such connection in the network.',
  MODEL_VERSION_LIMIT: 'Too many versions of the neural network are saved.',
  ROLLBACK_TARGET_INVALID: 'You cannot go back to this version.',
  OBSERVATION_SIZE_MISMATCH: 'This set of sensor values does not fit this network.',
  OBSERVATION_OUT_OF_RANGE: 'The sensor value is outside the allowed range.',
  PACK_NOT_AVAILABLE: 'This training pack is not available right now.',
  PACK_LIMIT_REACHED: 'You have already bought this pack as many times as allowed.',
  STRATEGY_NOT_ALLOWED: 'You cannot choose this strategy on this level.',
  UPGRADE_NOT_AVAILABLE: 'This upgrade is not available right now.',
  UPGRADE_ALREADY_OWNED: 'You already have this upgrade.',
  ALIAS_REJECTED: 'This nickname cannot be used. Think of another one.',
  SESSION_FULL: 'There are no free places in this lesson.',
  WORLD_NOT_ACTIVE: 'This game world is not available right now.',
  RATE_LIMITED: 'Too many tries in a row. Wait a little.',
  INTERNAL_ERROR: 'Something went wrong on our side. Please try again a bit later.',
};

/** Texts of the one command pattern (`usePlayerCommand`). */
export const COMMAND_TEXTS = {
  NETWORK: 'No connection. Your action is safe: press again when the connection is back.',
  CONFLICT: 'The data has changed. We have shown the new state; please repeat the action.',
  /** A refusal whose code has no text of its own. */
  FAILED: 'That did not work. Please try again.',
  /** `Too many requests. Wait {seconds} s.` */
  RATE_LIMITED: (seconds: number): string => `Too many requests. Wait ${String(seconds)} s.`,
} as const;

/** Why every mutation control is locked right now. */
export const LOCK = {
  PAUSED: 'Paused: the teacher has stopped the game.',
  OFFLINE: 'No internet: actions will switch on when the connection is back.',
  RECONNECTING: 'Restoring the connection: actions will switch on in a moment.',
  LOADING: 'Loading data…',
} as const;

/** What a model version came from. */
export const MODEL_ORIGIN_TEXTS: Record<ModelOrigin, string> = {
  INITIAL: 'First version',
  ARCHITECTURE: 'New architecture',
  MANUAL_WEIGHTS: 'Weights changed by hand',
  TRAINED: 'After training',
  ROLLBACK: 'Back to an earlier version',
  UPGRADE: 'New sensor',
};

/** Names of the levels. */
export const STAGE_TITLES = { 1: 'Architect', 2: 'Trainer', 3: 'Navigator', 4: 'Pathfinder', 5: 'Traveller' } as const;

/** Name of the game currency. */
export const CURRENCY = 'Development points';

/** Texts of the shell: join, recovery, lobby, play page, waiting and final views. */
export const SHELL_TEXTS = {
  GUIDE_LINK: 'How to play',
  LOADING: 'Loading the game…',
  LOAD_FAILED: 'The game did not load',
  LOAD_FAILED_HINT: 'Check your internet. We will keep trying.',
  RETRY: 'Try again',
  JOIN: {
    HEADING: 'Join the game',
    CODE: 'Lesson code',
    ALIAS: 'Nickname',
    ROBOT_NAME: 'Robot name',
    BODY_COLOR: 'Body colour',
    EYES: 'Eyes',
    DETAIL: 'Detail',
    SUBMIT: 'Join',
    REAL_NAME_WARNING: 'Do not write your real name or surname — make up a nickname.',
    HAVE_RECOVERY_CODE: 'I have a recovery code',
    CODE_HINT: 'Six characters from the screen or the QR link.',
    CHECKING_CODE: 'Looking for the lesson…',
    /** `{title}: {count} of {max} players` */
    SESSION_LINE: (title: string, count: number, max: number): string =>
      `${title}: ${String(count)} of ${String(max)} players`,
    NOT_JOINABLE: 'You cannot join this lesson right now.',
    ALIAS_INVALID: 'Nickname: 2 to 20 characters, letters, digits, space, “_” or “-”.',
    ROBOT_NAME_INVALID: 'Robot name: 2 to 20 characters, letters, digits, space, “_” or “-”.',
    CODE_INVALID: 'The lesson code is six characters.',
    ROBOT_PREVIEW: 'This is how your robot will look',
    /** A live cookie on the join page: `You are already in the game as {alias}.` */
    CONTINUE_LINE: (alias: string): string => `You are already in the game as ${alias}.`,
    CONTINUE: 'Continue the game',
  },
  RECOVERY: {
    HEADING: 'Your recovery code',
    HINT: 'Write it down or take a screenshot: with it you can get back into the game if the page closes.',
    START: 'Start',
  },
  RECOVER: {
    HEADING: 'Back to the game',
    CODE: 'Lesson code',
    RECOVERY_CODE: 'Recovery code',
    SUBMIT: 'Rejoin',
    RECOVERY_CODE_HINT: 'Format XXXX-XXXX.',
    CODE_INVALID: 'The lesson code is six characters.',
    RECOVERY_CODE_INVALID: 'A recovery code looks like this: XXXX-XXXX.',
    BACK_TO_JOIN: 'Back to joining',
  },
  LOBBY: {
    READY: 'I’m ready',
    NOT_READY: 'I’m not ready yet',
    WAITING: 'Waiting for the lesson to start',
    HELP: 'When the teacher starts, the first level will open. Until then you can check how your robot looks.',
    ROBOT_LINE: (robotName: string): string => `Your robot: ${robotName}`,
  },
  HEADER: {
    ATTEMPTS: (used: number, max: number): string => `${String(used)} of ${String(max)}`,
    ATTEMPTS_LABEL: 'Scored runs',
    BALANCE_LABEL: CURRENCY,
    LEVEL: (title: string): string => `Level: ${title}`,
  },
  PAUSE: {
    TITLE: 'Paused',
    DEFAULT_MESSAGE: 'The teacher has stopped the game. We will carry on soon.',
    READING_ALLOWED: 'You can still look at results and history.',
  },
  TABS: { LABEL: 'Game sections' },
  HISTORY: { LINK: 'All attempts' },
  /** One idea of each new level, shown above the map. */
  LEVEL_HINTS: {
    3: 'This is a new map: a brain trained on the old one will make mistakes here. Train it again; a sensor may help.',
    4: 'The finish sensors work only in the highlighted zone. Elsewhere they read 0. Teach the robot what to do then.',
    5: 'The robot trains on two practice maps and makes its scored run on a third. Memorising one route will not help.',
  },
  STAGE_COMPLETE: {
    ASK: 'Finish the level',
    CONFIRM: 'Yes, finish',
    CANCEL: 'Keep playing',
    WARNING: 'You will not be able to come back to this level: next we wait for the teacher.',
    NEED_ATTEMPT: 'First do at least one scored run.',
  },
  WAITING: {
    HEADING: 'Level complete',
    WAIT: 'Waiting for the teacher: they will open the next level.',
    BEST: 'Your best result',
    NO_BEST: 'No scored results yet.',
    NETWORK: 'Your neural network',
    HELP: 'While you wait, you can look at your network and your attempts.',
    HISTORY_LINK: 'Open attempt history',
  },
  FINAL: {
    HEADING: 'Results',
    CANCELLED: 'The lesson was cancelled',
    CANCELLED_HINT: 'The teacher ended the lesson early. Thanks for playing!',
    STAGE_SCORE: (title: string): string => `${title}: result`,
    NO_SCORE: '—',
    OVERALL: 'Overall result',
    PLACE_OVERALL: 'Place overall',
    PLACE_QUALITY: 'Place for quality',
    PLACE_SPEED: 'Place for speed',
    PLACE: (position: number | null, count: number): string =>
      position === null ? '—' : `${String(position)} of ${String(count)}`,
    PERCENT_LABEL: 'Training successes',
    PERCENT: (percent: number | null): string =>
      percent === null
        ? 'No finish this time. Neural networks learn step by step — that is normal.'
        : `The robot reached the finish in ${String(percent)} % of training episodes`,
    LEARNED: 'What your robot learned',
    LEARNED_UP: (first: number, last: number): string =>
      `At the start of training ${String(first)} % of episodes were successful, at the end ${String(last)} %.`,
    LEARNED_FLAT: 'Training does not always give a visible result at once — that is normal for neural networks.',
    NEXT: 'Next step',
    HISTORY_LINK: 'Open attempt history',
  },
  STATIC_CHECK: {
    HEADING: 'Check the neural network',
    HINT: 'Choose the sensor values and see what the robot decides.',
    CHECK: 'Check',
    CHECKING: 'Working it out…',
    SENSOR_ON: 'on',
    SENSOR_OFF: 'off',
    RESULT: 'The robot will choose',
    SCORES: 'Action values',
    FAILED: 'The check did not work. Please try again.',
  },
} as const;

/** Names of the avatar choices of the customizer. */
export const AVATAR_TEXTS = {
  bodyColor: {
    SKY: 'Sky',
    TEAL: 'Teal',
    MINT: 'Mint',
    VIOLET: 'Violet',
    AMBER: 'Amber',
    CORAL: 'Coral',
  },
  eyeStyle: { ROUND: 'Round', OVAL: 'Oval', VISOR: 'Visor', PIXEL: 'Pixels' },
  detail: { NONE: 'No detail', ANTENNA: 'Antenna', STRIPES: 'Stripes', BOLTS: 'Bolts' },
} as const satisfies { [K in keyof AvatarDto]: Record<AvatarDto[K], string> };
