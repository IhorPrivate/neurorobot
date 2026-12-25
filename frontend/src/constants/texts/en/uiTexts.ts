import type { RobotState } from '@/types/scene';

/** Tabs of the player screen: map, the robot's brain, history of attempts. */
export const PLAYER_TAB_LABELS = { map: 'Map', brain: 'Brain', history: 'History' } as const;

/** Text label of every robot state; shown as text, never only as colour or animation. */
export const ROBOT_STATES = {
  IDLE: 'Waiting',
  THINKING: 'Thinking',
  MOVING: 'Moving',
  SUCCESS: 'Made it!',
  MISTAKE: 'The neural network tried another route',
  TRAINING: 'Learning',
  PAUSED: 'Paused',
} as const satisfies Record<RobotState, string>;

/** English texts of the map, replay, layout and board components. */
export const UI_TEXTS = {
  MAP: {
    WALL: 'Wall',
    HAZARD: 'Danger zone',
    BONUS: 'Bonus',
    BONUS_TAKEN: 'Bonus collected',
    GOAL: 'Finish',
    START: 'Start',
    MAP_INVALID: 'The map is not available',
    GOAL_ZONE: 'Finish sensor zone',
    MAPS: 'Maps of the level',
    SCORED_MAP: 'Scored',
    /** `Practice {n}`. */
    PRACTICE_MAP: (n: number): string => `Practice ${String(n)}`,
    PRACTICE_NOTE: 'The robot trains on this map. The scored run is on the scored map.',
  },
  REPLAY: {
    /** Accessible name of the replay controls group. */
    CONTROLS: 'Replay controls',
    PLAY: 'Play',
    PAUSE: 'Pause',
    PREV: 'Previous step',
    NEXT: 'Next step',
    INITIAL: 'Start',
    /** `Step {k} of {n}`. */
    STEP: (k: number, n: number): string => `Step ${String(k)} of ${String(n)}`,
  },
  COMMON: {
    CLOSE: 'Close',
    PENDING: 'Please wait…',
    LOADING: 'Loading…',
  },
  LANGUAGE: {
    GROUP: 'Interface language',
  },
  NOT_FOUND: {
    TITLE: 'Page not found',
    TEXT: 'There is nothing at this address.',
    JOIN_LINK: 'Join a lesson',
  },
  BOARD: {
    PRELIMINARY: 'Preliminary',
    FINAL: 'Final',
    OVERALL: 'Overall',
    QUALITY: 'Quality',
    SPEED: 'Speed',
    EMPTY: 'No results yet',
    COLUMN_PLACE: 'Place',
    COLUMN_PLAYER: 'Player',
    COLUMN_ROBOT: 'Robot',
    COLUMN_SCORE: 'Score',
    NO_SCORE: '—',
    QR_HINT: 'Point your phone camera here',
  },
  CHART: {
    MEAN_REWARD: 'Average reward',
    SUCCESS_RATE: 'Success rate',
    EPISODE: 'Episode',
    NO_DATA: 'Training has not started yet',
  },
} as const;
