import type { TextShape } from '../shape';
import type { GUIDE_LESSON_TEXTS as UK } from '../uk/guideLessonTexts';

/** English texts of the class deck (feature 23). */
export const GUIDE_LESSON_TEXTS = {
  DECK_LABEL: 'Presentation: how to play the game', EXIT: 'Close',
  SLIDES: {
    hello: { TITLE: 'Teach a robot to drive', LEAD: 'Today everyone builds a neural network that drives a robot across a map.', POINTS: ['Build a neural network', 'Train it to drive', 'Compare results on the projector'] },
    join: { TITLE: 'Join with the QR code', LEAD: 'Scan the code, pick a nickname, name your robot and keep your recovery code.', POINTS: ['Scan the QR code', 'Pick a game nickname', 'Name and colour your robot'] },
    loop: { TITLE: 'How a game goes', LEAD: 'The game is a cycle: set up, train, make a scored run, look, improve.', POINTS: ['Two levels: Architect and Trainer', 'Up to 3 scored runs on each', 'In a run the robot drives itself'] },
    sensors: { TITLE: 'What the robot sees: sensors', LEAD: 'A sensor answers yes or no, as 1 or 0. Sensors are all the robot knows about the map.', HINT: 'Switch on sensors and watch the action' },
    network: { TITLE: 'Network: from sensors to actions', LEAD: 'Sensors go in, three actions come out. The robot takes the action with the highest value.', POINTS: ['Inputs are sensors', 'A hidden layer may be between', 'Outputs are actions'] },
    weights: { TITLE: 'Weights: strength of a link', LEAD: 'Every link has a weight from −1 to +1: plus pushes towards the action, minus away.', HINT: 'Compare plus and minus' },
    architect: { TITLE: 'Level 1: Architect', LEAD: 'Pick the architecture, then train and run. More neurons do not mean better.', POINTS: ['Build network', 'Demo training', 'Start scored run'] },
    run: { TITLE: 'Scored run: robot drives itself', LEAD: 'The robot drives to the finish alone, around walls and danger zones.', POINTS: ['Up to 3 runs on a level', 'The best run counts', 'Replay: under History'] },
    score: { TITLE: 'What the points are made of', LEAD: 'A run’s score is half quality and half speed. Mistakes lower the quality.', HINT: 'Change the numbers with + and −' },
    training: { TITLE: 'Training: the robot learns alone', LEAD: 'The robot tries many times: a reward for progress, a penalty for crashes.', HINT: 'Start training and watch the chart' },
    trainer: { TITLE: 'Level 2: Trainer', LEAD: 'Choose a strategy: Explorer, Cautious or Reward seeker.', POINTS: ['Set weights by hand', 'Training strategies', 'Buy with development points'] },
    rating: { TITLE: 'Rating on the projector', LEAD: 'Three tables change during play and become final when the lesson ends.', POINTS: ['Overall rating', 'Quality', 'Speed'] },
    go: { TITLE: 'Mistakes are normal. Let’s go!', LEAD: 'Networks learn step by step, and so do we: try, look, change, try again.', POINTS: ['Up to 3 runs on a level', 'Ask when you are stuck', 'Press “I’m ready” to start'] },
  },
} as const satisfies TextShape<typeof UK>;
