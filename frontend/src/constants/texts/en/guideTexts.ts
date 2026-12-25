import type { TextShape } from '../shape';
import type { GUIDE_TEXTS as UK } from '../uk/guideTexts';

/** English texts of the guide deck and its widgets (feature 21). */
export const GUIDE_TEXTS = {
  DECK: { PREV: 'Back', NEXT: 'Next', PROGRESS: 'Presentation progress', POSITION: (k: number, n: number): string => `Slide ${String(k)} of ${String(n)}` },
  ART: {
    robot: 'A robot that drives across the map, cell by cell.',
    join: 'A phone with a QR code and a lesson code.',
    loop: 'The game cycle in a ring: set up, train, run, look.',
    layers: 'Sensors, a hidden layer and actions of the neural network.',
    architectures: 'Three networks: no hidden layer, 2 neurons and 3 neurons.',
    map: 'The map: start, finish, a wall, a danger zone and a bonus.',
    strategies: 'Three strategies: explorer, cautious, reward seeker.',
    podium: 'Three ranking tables: overall, quality and speed.',
    attempts: 'Three scored runs, with the best one marked.',
  },
  ART_WORDS: { LOOP: ['Set up', 'Train', 'Run', 'Look'], LAYERS: ['Sensors', 'Hidden layer', 'Actions'], ATTEMPT: (n: number): string => `Scored run ${String(n)}` },
  SENSORS: {
    TITLE: 'The robot’s sensors and choices',
    SENSOR: { wall_ahead: 'Wall ahead', goal_left: 'Finish to the left', goal_right: 'Finish to the right' },
    ACTION: { forward: 'Forward', left: 'Left', right: 'Right' },
    CHOSEN: (action: string): string => `The robot will choose: ${action}`,
    SCORE: 'value',
    WEIGHT: 'weight',
    WEIGHT_OF: (sensor: string, on: boolean): string => `${sensor} (${on ? 'on' : 'off'}):`,
  },
  TRAINING: {
    TITLE: 'Training the neural network',
    TRAIN: 'Start training',
    RESET: 'Start over',
    EPISODES: (n: number): string => `Episodes: ${String(n)}`,
    SUCCESS: (percent: number): string => `Successes: ${String(percent)} %`,
    NOTE: 'The result is not guaranteed',
    CHART: 'Share of successes during training',
  },
  SCORE: {
    TITLE: 'How the score is counted',
    COLLISIONS: 'Collisions',
    STEPS: 'Steps',
    STEPPER: {
      collisions: { less: 'Fewer collisions', more: 'More collisions' },
      steps: { less: 'Fewer steps', more: 'More steps' },
    },
    FORMULA: 'Score = half quality + half speed',
  },
} as const satisfies TextShape<typeof UK>;
