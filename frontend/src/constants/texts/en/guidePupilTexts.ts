import type { TextShape } from '../shape';
import type { GUIDE_PUPIL_TEXTS as UK } from '../uk/guidePupilTexts';

/** English texts of the pupil's guide (feature 22). Same keys and points as `../uk/guidePupilTexts`. */
export const GUIDE_PUPIL_TEXTS = {
  DECK_LABEL: 'How to play the game', EXIT: 'Close', FINISH: 'Play!',
  SLIDES: {
    goal: {
      TITLE: 'Teach the robot to drive itself',
      LEAD: 'You don’t steer the robot. You train its neural network, and it drives to the finish.',
      POINTS: ['Levels: “Architect” and “Trainer”', 'Up to 3 scored runs on each level', 'Score for quality and speed'],
    },
    sensors: {
      TITLE: 'The robot sees with sensors',
      LEAD: 'Sensors show what the robot sees. Its network scores three actions; the top one wins.',
      HINT: 'Switch a sensor on and see the choice',
    },
    architect: {
      TITLE: 'Level 1: Architect',
      LEAD: 'More neurons is not always better. Before a scored run, try “Demo training” for free.',
      POINTS: ['In “Brain”: choose an architecture', 'Then “Build network”', 'In “Map”: “Start scored run”'],
    },
    trainer: {
      TITLE: 'Level 2: Trainer',
      LEAD: 'Buy training with development points and pick a strategy. The result is not guaranteed.',
      HINT: 'Press “Start training”, watch the curve',
    },
    score: {
      TITLE: 'What the score is made of',
      LEAD: 'Half the score is for quality (fewer collisions) and half for speed (fewer steps).',
      HINT: 'Press + and − and watch the score',
    },
    start: {
      TITLE: 'Mistakes are normal',
      LEAD: 'A run without a finish is still information: “The neural network tried another route.”',
      POINTS: ['Only the best run counts', 'Earlier versions are kept', 'Change the network and try again'],
    },
  },
} as const satisfies TextShape<typeof UK>;
