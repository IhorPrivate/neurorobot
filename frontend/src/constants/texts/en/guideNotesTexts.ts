import type { TextShape } from '../shape';
import type { GUIDE_NOTES_TEXTS as UK } from '../uk/guideNotesTexts';

/** English notes of the lecturer and labels of the lecturer's view (feature 23); loaded only for a logged-in teacher. */
export const GUIDE_NOTES_TEXTS = {
  VIEW: { TABS: 'View', TAB_NOTES: 'Notes', TAB_SLIDE: 'Slide', SAY: 'Say', ASK: 'Ask the class', SHOW: 'Show' },
  TIMER: { LABEL: 'Presentation timer', START: 'Start', PAUSE: 'Pause', RESET: 'Reset', TOTAL: 'Total', SLIDE: 'Slide', IDLE: 'The timer is not running',
    ON_TIME: 'On time', SLIDE_OVER: 'Slide time is up', BEHIND: 'Behind the plan' },
  NOTES: {
    hello: {
      SAY: ['Introduce yourself and say that in 30 minutes everyone builds a small but real neural network.', 'Stress that nothing needs to be known in advance, and the phone is the control panel.'],
      ASK: ['Who has used something with AI today?'],
      SHOW: ['The projector lobby with the QR code and the “Joined” counter'],
    },
    join: {
      SAY: ['Say that no account or e-mail is needed, and a nickname is used instead of the real name.', 'Ask everyone to take a screenshot of the recovery code: it brings them back if the page closes.'],
      ASK: ['Does everyone see “Waiting for the lesson to start”?'],
      SHOW: ['The “Joined: N” counter and the lesson code for those who type it in'],
    },
    loop: {
      SAY: ['Say that nobody steers the robot: in a scored run you only watch.', 'Tell the class that the teacher opens each next level for everyone at once: up to 5 levels, as many as time allows.', 'For yourself: a lesson with two levels takes 30 minutes; each further level adds about 8 to 9 minutes.'],
      ASK: ['How is this different from a usual game?'],
      SHOW: ['The tabs “Map”, “Brain” and “History” on a pupil’s phone'],
    },
    sensors: {
      SAY: ['Name the four sensors at the start: “Wall ahead”, “Finish in front”, “Finish to the left” and “Finish to the right”.', 'The slide shows three of them. “Danger sensor” and “Bonus sensor” are bought from level 2 on; the bonus one reads −1 left, 1 right.'],
      ASK: ['A wall ahead and the finish to the left: what should the robot do?'],
      SHOW: ['Switch the sensors on the slide and show the class the answer'],
    },
    network: {
      SAY: ['Say that a value is not a probability: the robot takes the action with the highest value.', 'Explain that a layer is a column of neurons between the inputs and the outputs.'],
      ASK: ['How many actions does the robot have, and what could a fourth be?'],
      SHOW: ['The “Brain” tab of a pupil, or the pupil’s page on the teacher’s panel'],
    },
    weights: {
      SAY: ['Go through one sum from the slide: each value is the sum of the weights of the sensors that are on.', 'Stress that the sign is written, not only coloured.'],
      ASK: ['Which weight would you give “Wall ahead” for “Forward”, and why a negative one?'],
      SHOW: ['Level 2: “Set the weights by hand”; on the slide: how the sum changes when you switch a sensor on'],
    },
    architect: {
      SAY: ['Say that a new network gets new weights, and the previous version is kept.', 'Say that the demo training is free, 30 episodes, and can be run up to 3 times.', 'On level 1 only the “Explorer” strategy is available.'],
      ASK: ['Is 3 neurons always better than 2?'],
      SHOW: ['The architecture chooser: after a change the network graph is redrawn'],
    },
    run: {
      SAY: ['Say that without a finish the game says “The neural network tried another route”: change the network or train it, then run again.', 'Remind them that a level can be finished early with “Finish the level”.'],
      ASK: ['What would you change if the robot walks in a circle?'],
      SHOW: ['A replay in “History”, step by step: “Play” and “Next step”'],
    },
    score: {
      SAY: ['Say that a run without a finish scores 0, but it stays in the history.', 'One best run counts as a whole, and “Development points” are not the score.'],
      ASK: ['What is better: fast with one collision, or slow without mistakes?'],
      SHOW: ['The slide: change the numbers with + and −; then “How scoring works” in the game'],
    },
    training: {
      SAY: ['Say that this is reinforcement learning, a real algorithm on the server, and an episode is one try from start to end.', 'Stress: “The result is not guaranteed”.', 'Level 5 “Traveller”: the robot trains on two practice maps and is scored on a third, the scored map. A memorised route does not help.'],
      ASK: ['Why did the curve go down after the second pack?'],
      SHOW: ['“Start training” and its chart; “What changed in the weights”'],
    },
    trainer: {
      SAY: ['Say that everyone starts with 100 development points: packs cost 30, 50 and 80, sensors 40 and 30.', 'A strategy changes the training, never the scoring. Going back to an earlier version is free.', 'Level 3 “Navigator”: a brain trained for one map makes mistakes on a new one. Say: train it again; “Starter training” is free.', 'Level 4 “Pathfinder”: over 4 cells from the finish, finish sensors are silent. Ask what the robot does with no signal: its network’s habit.'],
      ASK: ['Which strategy would you take first, and why?'],
      SHOW: ['The sensor shop, the training strategies and “Model versions”'],
    },
    rating: {
      SAY: ['Say that the board shows only nicknames and robot names, and it is marked “Preliminary” until the lesson ends.', 'Everyone sees their own result on the phone.', 'Warn the class: when a new level opens, the values in the tables go down, because they are divided by the number of levels opened.'],
      ASK: ['In which table do you want to be first?'],
      SHOW: ['The rating board on the projector'],
    },
    go: {
      SAY: ['Say that “Paused” means eyes on the board.', 'Stress that nobody loses here: every run teaches the robot something.'],
      ASK: ['Any question before we start?'],
      SHOW: ['“Start” on the teacher’s panel; the phones open level 1'],
    },
  },
} as const satisfies TextShape<typeof UK>;
