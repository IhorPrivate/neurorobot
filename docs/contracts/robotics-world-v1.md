# Robotics pilot world, version 1.1.0 (numbers)

World key `robotics`, version `1.1.0`, type `GRID_NAVIGATION`. Implemented by
`feature/03-game-core-robotics` in `ua.nure.neurorobot.worlds.robotics` behind the `WorldAdapter`
port of `docs/architecture.md` section c.1. Every price, coefficient, limit and hyperparameter of
this file lives in the world manifest (`world_modules.manifest`, section 17 below), never in engine
code: changing one is a new manifest version. The maps, the goal-sensor range of level 4 and the
practice maps of level 5 are data of the adapter package.

Version 1.1.0 (feature 25, plan "three new levels") adds the levels 3 "Navigator", 4 "Pathfinder"
and 5 "Traveller" (sections 18 to 20), the range of the goal sensors (section 4), the practice
maps of training (section 9), the free pack `train.starter` (section 14) and the rating over the
levels that were run (section 13). The maps, limits, seeds and numbers of levels 1 and 2 are those
of version 1.0.0; their digests change only by the version inside the string. No record of
`worlds.sdk` changed. Version 1.0.0 is no longer installed: migration `V3__levels.sql` removes its
sessions and its `world_modules` row.

How firm the numbers are:

- **Fixed by the specification:** at most 3 scored attempts per level, three strategies,
  quality and speed weigh 50/50, the best attempt of a level counts as a whole. The specification
  starts with two levels and lets their number grow; this version has five.
- **Proposed by the specification and taken as proposed:** robotics as the pilot world, the
  coefficients 12 / 6 / 3, speed measured in game ticks, score 0 for a failed attempt, the
  tie-break order, the weight range -1..+1, simplified DQN.
- **First guesses of this contract, to be tuned by features 02 and 03:** everything marked
  *(first guess)* below. They were chosen with a throwaway numpy prototype (section 12), not with
  the Java engine and not with pupils.
- **Chosen by generation and measurement (version 1.1.0):** the maps, limits and seeds of levels 3
  to 5, with a second throwaway prototype (section 12.1); feature 26 repeated it in Java (section
  12.1, "Java engine").

## 1. Geometry

- The grid has `width` columns and `height` rows. `x` grows to the right from 0, `y` grows
  downwards from 0. Everything outside the grid behaves like a wall.
- The robot occupies one cell and has a heading: `N` (0, -1), `E` (1, 0), `S` (0, 1), `W` (-1, 0),
  with indexes 0, 1, 2, 3.
- Relative to the heading: *ahead* is the heading vector; *left* is the heading turned 90 degrees
  counter-clockwise (index - 1 modulo 4); *right* is clockwise (index + 1 modulo 4).
- Goal offset in the robot's frame: `forward = (goal - position) . ahead`,
  `lateral = (goal - position) . right` (positive lateral: the goal is to the right).
- Cell index, used in the state: `y * width + x`.

Legend of the maps: `.` free, `#` wall, `S` start, `G` goal, `!` hazard (passable, a dangerous
decision when entered), `*` bonus (passable, collected once per run when entered).

## 2. Level 1 "Architect": map and seed

Grid 6 x 5. Start (0, 4) heading `E`. Goal (5, 0). No hazards, no bonuses. Challenge seed `1001`.

```
     x  0 1 2 3 4 5
y 0     . . . . . G
y 1     . # . . . .
y 2     . . . # . .
y 3     . . . # . .
y 4     S . . . . .
```

Walls: (1, 1), (3, 2), (3, 3). Theoretical minimum: **9 ticks**.

## 3. Level 2 "Trainer": map and seed

Grid 8 x 7. Start (0, 6) heading `E`. Goal (7, 0). Challenge seed `2002`.

```
     x  0 1 2 3 4 5 6 7
y 0     . . . . . . . G
y 1     . # . . . # . .
y 2     ! . . # . . * .
y 3     . . . . . . . .
y 4     . . # . * # . .
y 5     . . . . . . . .
y 6     S . . ! . . ! .
```

Walls: (1, 1), (5, 1), (3, 2), (2, 4), (5, 4). Hazards: (0, 2), (3, 6), (6, 6). Bonuses in reading
order: `b1` at (6, 2), `b2` at (4, 4). Theoretical minimum: **13 ticks** (a path without any
mistake exists with that length; the shortest path through hazards is not shorter).

Why the map looks like this *(first guess)*: the two plain routes of a model that cannot see
hazards (east first along the bottom row, or north first along the left column) each cross
hazards; a model with the hazard sensor can step aside without losing ticks; bonus `b2` lies next
to a mistake-free shortest route, bonus `b1` costs two extra ticks. No free cell has walls on all
three sides the robot can move to, so the robot can never be boxed in.

Levels 3, 4 and 5: sections 18, 19 and 20.

Variants: each level has exactly one scored variant in version 1.1.0.
`createChallengeSeed(sessionSeed, stage, attemptNo)` returns the level's challenge seed for every
session and every attempt number, so all participants and all attempts of a level see the same
map. The variant is `seed mod (number of variants)`, which is 0. The environment itself uses no
randomness in `SCORED` mode. In `TRAINING` mode the seed chooses the start pose of
random-start episodes and, on level 5, the practice map (section 9).

`environmentDigest(seed, stage)` is the SHA-256 (hex) of the UTF-8 string
`robotics|1.1.0|<stage>|<variant>|<rows joined by "/" without spaces>|<start heading>|<tickLimit>|rules-1`,
where the rows are those of the scored map. A level with a goal-sensor range `R` (section 4)
appends `|range-<R>`; a level with practice maps (section 9) then appends
`|practice-<rows of practice map 1>~<rows of practice map 2>`, each joined by "/" as well. The five
strings of version 1.1.0, each on one line:

```
robotics|1.1.0|1|0|.....G/.#..../...#../...#../S.....|E|30|rules-1
robotics|1.1.0|2|0|.......G/.#...#../!..#..*./......../..#.*#../......../S..!..!.|E|50|rules-1
robotics|1.1.0|3|0|.....#...G/........../...#.#...*/#.#....#../..#..#.#../....!#.#../..#.*..#../S!...#.!..|E|60|rules-1
robotics|1.1.0|4|0|....#.!.#.G/.##!#.#..../..#......../#.....#.!*./...#..#*.##/.##.....#../....###..../S.......#..|E|70|rules-1|range-4
robotics|1.1.0|5|0|.*.......G/.....##.../!........./#.......!./..###.##../.#!.#.##.#/......##../S.....*...|E|60|rules-1|practice-#........G/.*....#.#./.#..#.!!!./..#.#....#/........../...##..##./.##......./S....!..*#~!..##....G/.#......*./..#..#.*.!/#...!...#./...#!...#./.#...#..../...#.#..../S..!.#..##
```

## 4. Observation keys

Order as listed (manifest order). A model reads the base keys of its level plus the keys of the
sensors its owner bought, in this order.

| # | Key | Base | Range | Value |
|---|---|---|---|---|
| 1 | `wall_ahead` | yes | 0 or 1 | 1 when the cell ahead is a wall or outside the grid |
| 2 | `goal_ahead` | yes | 0 or 1 | 1 when `forward > 0` (the goal is somewhere in front, not exactly beside or behind) |
| 3 | `goal_left` | yes | 0 or 1 | 1 when `lateral < 0` |
| 4 | `goal_right` | yes | 0 or 1 | 1 when `lateral > 0` |
| 5 | `hazard_ahead` | no, upgrade `sensor.hazard_ahead` | 0 or 1 | 1 when the cell ahead is a hazard |
| 6 | `bonus_side` | no, upgrade `sensor.bonus_side` | -1, 0 or 1 | -1 when the cell to the left holds an uncollected bonus; otherwise 1 when the cell to the right does; otherwise 0 |

Range of the goal sensors (version 1.1.0). A level may limit them: on a level with a goal-sensor
range `R`, `goal_ahead`, `goal_left` and `goal_right` are all 0 while the Manhattan distance from
the robot's cell to the goal is greater than `R`; at a distance of `R` or less they have the values
of the table. Level 4 has `R = 4`; the other levels have no range. The rule holds in both run modes
and changes no other key.

A base model therefore has 4 inputs; with both sensors 6. The robot does not see side walls and,
without the upgrade, does not see hazards: that is intended, it is what the upgrades and the
mistake counters are about.

## 5. Action keys

Order as listed (output-neuron order). All three are available in every non-final state.

| # | Key | Effect |
|---|---|---|
| 1 | `MOVE_FORWARD` | keep the heading, try to advance one cell |
| 2 | `MOVE_LEFT` | turn 90 degrees left, then try to advance one cell in the new heading |
| 3 | `MOVE_RIGHT` | turn 90 degrees right, then try to advance one cell in the new heading |

There is no action that only turns. Reason: a frozen greedy model with pure turn actions very
often ends in a left-right spin without moving; with these actions a weak model still visibly
moves and collects mistakes instead.

In a scored run the action is the one with the largest Q-value; equal values go to the action
that comes first in this table.

## 6. Step rules

`step(state, action)` does exactly this, in this order:

1. New heading: unchanged for `MOVE_FORWARD`; rotated left or right for the other two.
2. Target cell: position plus the new heading vector.
3. Target is a wall or outside the grid: outcome `COLLISION`. The position does not change; the
   new heading stays.
4. Otherwise the robot moves to the target, and exactly one of these applies first:
   - target is the goal: outcome `GOAL`; the run ends successfully;
   - target is a hazard: outcome `HAZARD`;
   - target was visited earlier in this run (the start cell counts as visited): outcome `REVISIT`.
5. If the robot moved onto a cell with an uncollected bonus: outcome `BONUS`; the bonus is
   collected. (A bonus cell is never a hazard or the goal.)
6. If the run did not end in step 4: outcome `PROGRESS` when the Manhattan distance to the goal
   became smaller, `REGRESS` when it became larger (neither after a collision).
7. Outcome `STEP` (always). `tick` grows by one.
8. End checks when the run did not end in step 4, in this order:
   - `SCORED` mode only: the full state (cell, heading, set of collected bonuses) equals a full
     state the run was in before, including the start state: the run ends as a failure with reason
     `LOOP`;
   - `tick` equals the level's `tickLimit`: the run ends as a failure with reason `TICK_LIMIT`.

`StepResult.outcomes` lists the outcomes in the order `GOAL | COLLISION | HAZARD | REVISIT`,
`BONUS`, `PROGRESS | REGRESS`, `STEP`. `mistakeDelta` is 1 for `COLLISION`, `HAZARD` or `REVISIT`
and 0 otherwise (a step has at most one mistake).

Mistake classes for scoring:

| Outcome | Category | Counter of the attempt |
|---|---|---|
| `COLLISION` | `COLLISION` | `collisions` |
| `HAZARD` | `DANGER` | `dangerous_decisions` |
| `REVISIT` | `OTHER_MISTAKE` | `other_mistakes` |

## 7. End of an episode and limits per level

| | Level 1 | Level 2 | Level 3 | Level 4 | Level 5 |
|---|---|---|---|---|---|
| Success | the robot enters the goal cell (`GOAL`) | same | same | same | same |
| Failure in a scored run | `LOOP` or `TICK_LIMIT` | same | same | same | same |
| End of a training episode | `GOAL` or `TICK_LIMIT` (no loop rule: exploration repeats states on purpose) | same | same | same | same |
| `tickLimit` (also the maximum steps of a training episode) *(first guess)* | 30 | 50 | 60 | 70 | 60 |
| `tickIntervalMs`, server pace of a scored run *(first guess)* | 400 | 350 | 300 | 300 | 300 |
| Longest possible scored run | 12 s | 17.5 s | 18 s | 21 s | 18 s |
| `maxAttempts` | 3 | 3 | 3 | 3 | 3 |

A blocked `MOVE_FORWARD` leaves the full state unchanged, so in a scored run it ends the run with
`LOOP` at once. A blocked side move changes the heading, so the run goes on with one collision.

## 8. Training reward policy

Rewards are used by training only. They never enter the rating, and currency is separate again.
All values *(first guess)*.

| Outcome | Category | Reward |
|---|---|---|
| `GOAL` | `GOAL` | +1.00 |
| `STEP` | `NEUTRAL` | -0.02 |
| `PROGRESS` | `NEUTRAL` | +0.05 |
| `REGRESS` | `NEUTRAL` | -0.05 |
| `COLLISION` | `COLLISION` | -0.30 |
| `HAZARD` | `DANGER` | -0.30 |
| `REVISIT` | `OTHER_MISTAKE` | -0.05 |
| `BONUS` | `BONUS` | +0.20 |

Reward of a step under a strategy = sum over its outcomes of `reward * multiplier(category)`
(`RewardPolicy.reward`). The reward stored with a scored step (`attempt_steps.reward`,
`attempts.reward_sum`) uses all multipliers 1 and is shown as a diagnostic only.

The progress shaping (`PROGRESS`, `REGRESS`) is what lets a tiny network learn within tens of
episodes; without it the goal reward alone is too sparse for the lesson's time budget.

## 9. The three strategies

Each strategy changes the training procedure in a way that can be measured; none changes scoring.
All values *(first guess)*.

| Parameter | `EXPLORER` | `CAUTIOUS` | `REWARD_SEEKER` |
|---|---|---|---|
| `epsilonStart` | 1.00 | 0.60 | 0.60 |
| `epsilonEnd` | 0.15 | 0.05 | 0.05 |
| `epsilonDecayFraction` | 0.80 | 0.50 | 0.50 |
| `collisionMultiplier` | 1.0 | 2.0 | 1.0 |
| `dangerMultiplier` | 1.0 | 2.5 | 1.0 |
| `bonusMultiplier` | 1.0 | 1.0 | 3.0 |
| Effective reward of `COLLISION` | -0.30 | -0.60 | -0.30 |
| Effective reward of `HAZARD` | -0.30 | -0.75 | -0.30 |
| Effective reward of `BONUS` | +0.20 | +0.20 | +0.60 |

Epsilon of the episode with 0-based index `i` in a job of `n` episodes
(`StrategyProfile.epsilonAt`): `epsilonStart + (epsilonEnd - epsilonStart) * min(1, i / max(1,
epsilonDecayFraction * n))`. Example for a 60-episode job: `EXPLORER` falls from 1.00 to 0.15
over the first 48 episodes; the other two fall from 0.60 to 0.05 over the first 30.

Texts for the player (`StrategyViewDto.description`):

- `EXPLORER`: "Tries random moves more often and for longer. Sees more situations, makes more
  mistakes while learning."
- `CAUTIOUS`: "Collisions and danger zones cost twice as much or more during training. Learns to
  keep away from risk; the route may get longer."
- `REWARD_SEEKER`: "Bonus items are worth three times more during training. Learns to pick them
  up, sometimes at the price of a longer route."

Level 1 allows `EXPLORER` only (the free demonstration training must be the same for everybody).
Levels 2 to 5 allow all three.

Start pose of training episodes: `randomStartEvery = 2`. Episodes with an even 0-based index start
from the level's start pose; episodes with an odd index start from a random free cell that is not
the goal, with a random heading, both drawn from the generator seeded with the episode seed. On
levels 1 to 4 the map of training is the scored map of the level.

Practice maps (version 1.1.0). On level 5 the map of a training episode is one of the level's two
practice maps (section 20), never the scored map: an episode from the start pose runs on practice
map 1; a random-start episode first draws the practice map from the generator seeded with the
episode seed (`nextInt(2)`: 0 is practice map 1, 1 is practice map 2), then the cell and the heading
as on every level. The state carries the number of its map (`GridState.map`, section 16); the step
rules, the sensors and the rewards of the episode use that map. A scored run always uses the scored
map.

Clarification (orchestrator, 10 Dec 2026): the trainer, not the world, applies `randomStartEvery`.
`WorldAdapter.initialState(seed, stage, TRAINING)` returns the level's start pose when `seed == 0`
and a random pose drawn from the generator seeded with `seed` for every other value. The trainer
passes 0 for start-pose episodes and a non-zero episode seed for random-start episodes (an episode
seed that derives to 0 is replaced by 1). On level 5 the same call chooses the practice map: seed 0
gives the start pose on practice map 1, every other seed the map and then the pose, as above.

## 10. Architectures

| | Level 1 | Level 2 | Levels 3, 4 and 5 (each) |
|---|---|---|---|
| Inputs | the 4 base keys | the 4 base keys plus bought sensors (4 to 6) | as level 2 |
| Outputs | 3 (section 5) | 3 | 3 |
| `allowedArchitectures` (hidden layers) | `[]`, `[2]`, `[3]` | `[]`, `[2]`, `[3]` | `[]`, `[2]`, `[3]` |
| `defaultArchitecture` (model created at join) | `[]` | (inherited from level 1) | (inherited from the level before) |
| Hidden activation | `TANH` | `TANH` | `TANH` |
| Output activation | `LINEAR` (Q-values) | `LINEAR` | `LINEAR` |
| `editableWeightSelectors` | none (no manual edits) | `w:*:*:*`, `b:*:*` (every weight and bias) | `w:*:*:*`, `b:*:*` |
| Parameter count for 4 inputs | `[]`: 12 weights + 3 biases; `[2]`: 14 + 5; `[3]`: 21 + 6 | same; each bought sensor adds one weight per neuron of the first layer | as level 2 |

Rules:

- Changing the architecture creates a new version with fresh parameters: weights uniform in
  -0.5..+0.5, biases 0. The generator is seeded with the first 8 bytes (big-endian) of
  SHA-256(`<participantId>:model:<revision>`), reduced to 53 bits, so the same participant and
  revision always give the same weights. Earlier versions stay available for comparison and rollback.
- The level 2 model is the level 1 current model, unchanged; in the same way the model of every
  next level is the current model of the level before it.
- A sensor upgrade appends its key to the model's `observationKeys` (manifest order is kept) and
  adds a zero weight per first-layer neuron: behaviour is identical until training or a manual edit.
- Every weight and bias is always within -1..+1; the editor's step is 0.05.
- A rollback target must have an architecture the current level allows; its inputs may be fewer
  than the sensors owned (the run then simply ignores the extra sensors).

Solvability, stated honestly. The maps of levels 1 and 2 are solved without any mistake by a direct model
(no hidden layer) and by a model with 2 hidden neurons whose weights are within -1..+1; the
reference weights below were run through the prototype of the step rules.

Reference direct model for the 4 base inputs (rows: outputs; columns: `wall_ahead`, `goal_ahead`,
`goal_left`, `goal_right`; then the bias):

| Output | `wall_ahead` | `goal_ahead` | `goal_left` | `goal_right` | bias |
|---|---|---|---|---|---|
| `MOVE_FORWARD` | -1.0 | +0.5 | 0 | 0 | 0 |
| `MOVE_LEFT` | 0 | 0 | +0.3 | 0 | +0.05 |
| `MOVE_RIGHT` | 0 | 0 | 0 | +0.3 | 0 |

Reference model with 2 hidden neurons: `h1 = tanh(goal_ahead - wall_ahead)`,
`h2 = tanh(goal_left - goal_right)`; `MOVE_FORWARD = h1`, `MOVE_LEFT = 0.5 * h2 + 0.05`,
`MOVE_RIGHT = -0.5 * h2`.

Results of the reference models in a scored run:

| Model | Level 1 | Level 2 |
|---|---|---|
| direct, 4 inputs | 9 ticks, no mistake, score 100 | 13 ticks, 2 hazards: quality 88, speed 100, score 94 |
| 2 hidden neurons, 4 inputs | 9 ticks, no mistake, score 100 | same as direct: 94 |
| direct, with `hazard_ahead` (weight -1.0 to `MOVE_FORWARD`) | | 13 ticks, no mistake, score 100 |
| direct, with both sensors (`bonus_side`: -0.6 to `MOVE_LEFT`, +0.6 to `MOVE_RIGHT`) | | 13 ticks, no mistake, score 100, bonus `b2` collected |
| direct, 4 inputs, turning towards the goal before going forward (`goal_left`, `goal_right` weights 0.7) | 9 ticks, no mistake, score 100 | 15 ticks, 2 collisions: quality 76, speed 86.667, score 81.333 |

What is not claimed: that a model with 3 hidden neurons is better than one with 2 or with none
(on these maps it is not, which is the lesson of level 1), and that training reaches the reference
weights.

Levels 3 to 5: the reference direct model is not a solution of levels 3 and 4 (it ends with `LOOP`),
and on level 5 it reaches the finish with 91.4 to 94.4 points; the figures and the best score any
model can reach on each map are in section 12.1.

## 11. DQN hyperparameters to start from

Algorithm key `dqn-simple`: epsilon-greedy behaviour, uniform replay buffer, target network, Huber
loss, plain stochastic gradient descent on the mean gradient of a batch, one gradient step per
environment step. All values *(first guess)*.

| Parameter (`TrainingDefaults`) | Value |
|---|---|
| `gamma` | 0.9 |
| `learningRate` | 0.05 |
| `batchSize` | 16 |
| `replayCapacity` | 2000 transitions |
| `targetSyncEvery` | 50 environment steps |
| `learnStartTransitions` | 32 |
| `huberDelta` | 1.0 |
| `parameterClip` | 1.0 (clamp of every weight and bias after each update) |
| `initWeightRange` | 0.5 |
| `randomStartEvery` | 2 |

TD target: `reward + gamma * max_a Q_target(next, a)`; for the step that reaches the goal the
target is the reward alone. A step that ends an episode by `TICK_LIMIT` is a cut-off, not a
terminal state: its target still bootstraps. The reward in the target is the strategy's reward
(section 8 and 9).

Seeds: the job seed (`training_jobs.seed`) is the first 8 bytes (big-endian) of
SHA-256(`<participantId>:train:<commandId>`), reduced to 53 bits. The algorithm seeds one generator
with it and draws everything from that generator in a fixed order: the seed of each episode
(passed to `initialState`), exploration decisions, random actions and replay samples. The same job
therefore gives the same model, also when it was paused and resumed from a checkpoint.

A job that would produce NaN or an infinite parameter fails (`NON_FINITE_VALUE`), stores nothing
and is refunded.

## 12. What the prototype measured

A throwaway numpy implementation of sections 6 to 11, 20 seeds per row, scored run with the
trained model. It is evidence that the numbers are in a workable region, not a result of the Java
engine; feature 02 repeats it as its own proof (plan section 7).

Level 1, strategy `EXPLORER`, training from fresh weights:

| Architecture | Episodes | Scored runs that reach the goal | Mean score (failures count 0) |
|---|---|---|---|
| `[]` | 20 | 20 of 20 | 96.4 |
| `[]` | 40 | 20 of 20 | 100.0 |
| `[2]` | 20 | 15 of 20 | 64.5 |
| `[2]` | 40 | 17 of 20 | 77.5 |
| `[2]` | 80 | 20 of 20 | 96.5 |
| `[3]` | 20 | 19 of 20 | 79.3 |
| `[3]` | 40 | 20 of 20 | 94.2 |
| `[3]` | 80 | 20 of 20 | 96.6 |

Level 2, model first trained 30 episodes on level 1, then trained on level 2:

| Inputs | Architecture | Strategy | Episodes | Goal reached | Mean score | Mean hazards entered | Mean bonuses |
|---|---|---|---|---|---|---|---|
| 4 | `[]` | (none) | 0 | 20 of 20 | 91.6 | 1.75 | 0 |
| 4 | `[]` | `EXPLORER` | 60 | 20 of 20 | 94.6 | 1.80 | 0 |
| 4 | `[]` | `CAUTIOUS` | 60 | 20 of 20 | 96.8 | 1.05 | 0 |
| 4 | `[3]` | (none) | 0 | 20 of 20 | 77.1 | 1.65 | 0 |
| 4 | `[3]` | `EXPLORER` | 60 | 20 of 20 | 93.5 | 1.90 | 0.05 |
| 4 | `[3]` | `CAUTIOUS` | 60 | 20 of 20 | 94.4 | 1.25 | 0 |
| 5 (`hazard_ahead`) | `[]` | `EXPLORER` | 60 | 20 of 20 | 100.0 | 0 | 0 |
| 5 (`hazard_ahead`) | `[3]` | `CAUTIOUS` | 60 | 19 of 20 | 94.7 | 0.11 | 0 |
| 6 (both sensors) | `[]` | `EXPLORER` | 120 | 20 of 20 | 100.0 | 0 | 0.70 |
| 6 (both sensors) | `[]` | `REWARD_SEEKER` | 120 | 20 of 20 | 98.6 | 0 | 0.75 |
| 6 (both sensors) | `[3]` | `EXPLORER` | 120 | 20 of 20 | 99.7 | 0.10 | 0.15 |
| 6 (both sensors) | `[3]` | `CAUTIOUS` | 120 | 20 of 20 | 100.0 | 0 | 0.35 |

What follows from it, and what has to be tuned:

- Learning works in tens of episodes; more hidden neurons need more episodes; the direct model
  learns fastest. That matches the teaching goal of level 1.
- Level 2 is easy: scores gather between 91 and 100 and many participants will reach 100. Places
  will then be decided by the tie-break order. If the pilot needs more spread, feature 03 should
  first try more hazards on the plain routes or a larger map (a new manifest version), before
  changing coefficients.
- The difference between strategies is real but small at 60 episodes (`CAUTIOUS` enters fewer
  hazards without the sensor). The multipliers are the first thing to tune.
- The prototype used its own random generator and plain SGD; the Java numbers will differ run by
  run, only the tendency is expected to hold.

### 12.1 Levels 3 to 5 (version 1.1.0)

A second throwaway prototype: the step rules, the sensors, the shortest path, the scoring, the
rewards with the strategy multipliers and the simplified DQN of sections 6 to 11 re-implemented in
C from this contract and from the Java sources, with its own random generator and without the time
limit of a job, plus the sensor range and the practice maps. It reproduces the deterministic rows
of the tables above exactly and the trained rows within the noise of 20 seeds. The tables of this
section are the prototype's figures, not results of the Java engine. Feature 26 repeated the
measurement on the Java engine: the deterministic figures are equal and the totals of the trained
cells agree. Of the 270 cells, 218 differ by at most 2 pupils of 20 and seven by 5 or more; the
largest difference is 7 (level 5, 6 inputs, `[]`, `EXPLORER` 120: 17 on the prototype, 10 on Java),
and a cell without training differs by up to 5 (level 4, 5 inputs, `[]`: 7 and 12). The Java
figures are in "Java engine (feature 26)", the last subsection of this section, and are the ones
to quote. The exact search named below assigns an action to every combination of inputs a run meets
and backtracks: it gives the best score any model with those inputs can reach on a map, whatever
its weights.

Set-up of every cell: 20 pupils (seeds 101 to 120). Each has a fresh model of the architecture,
30 demo episodes on level 1, the sensors of the column bought on level 2, 60 `EXPLORER` episodes
on level 2; before level 4 also 60 + 60 `EXPLORER` episodes on level 3; before level 5 also
60 + 60 on level 4 (with its fog). On the level: the packs of the column with one strategy.
Budgets as real packs: 60 = the free starter pack; 120 = starter + `train.medium` (50 coins);
240 = starter + `train.large` + `train.medium` (130 coins). A cell is "goal reached of 20, mean
score with a failure counted as 0". EXP, CAU, REW are the three strategies.
One cell has a noise of about 10 points from one set of seeds to another and differs between the
prototype and the Java engine by up to 7 pupils of 20; read rows and columns, not single cells.

#### Level 3 "Navigator" (section 18)

10 x 8, start (0, 7) heading E, finish (9, 0), tick limit 60. Minimum 16 ticks (also through
hazards). No dead end. Exact search: 86.1 with 4 inputs (19 ticks, one collision), 100 with 5 or
6 inputs. The reference direct model of section 10: `LOOP` after 13 ticks with 4, 5 and 6 inputs.

5 inputs (`hazard_ahead`):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 2/20 9.4 | 19/20 89.7 | 18/20 85.0 | 18/20 85.0 | 20/20 94.1 | 20/20 94.0 | 20/20 94.7 | 20/20 94.2 | 20/20 96.1 | 20/20 95.3 |
| `[2]` | 8/20 31.5 | 15/20 68.8 | 17/20 79.5 | 19/20 89.7 | 19/20 81.7 | 19/20 88.8 | 20/20 94.1 | 20/20 89.6 | 20/20 93.6 | 20/20 95.3 |
| `[3]` | 6/20 27.3 | 13/20 60.6 | 18/20 85.1 | 18/20 85.0 | 20/20 92.4 | 20/20 94.4 | 20/20 94.7 | 19/20 89.0 | 20/20 94.4 | 20/20 95.3 |

4 inputs (no sensor bought):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 1/20 3.9 | 17/20 66.8 | 18/20 70.7 | 20/20 78.6 | 20/20 74.3 | 20/20 75.0 | 20/20 74.4 | 20/20 73.1 | 20/20 74.6 | 20/20 73.5 |
| `[2]` | 6/20 22.7 | 11/20 43.1 | 14/20 55.0 | 18/20 70.7 | 19/20 69.5 | 18/20 66.1 | 20/20 73.7 | 20/20 75.3 | 20/20 73.2 | 20/20 74.3 |
| `[3]` | 5/20 19.7 | 12/20 47.2 | 14/20 55.4 | 14/20 55.0 | 19/20 69.4 | 19/20 70.1 | 20/20 74.6 | 20/20 74.0 | 19/20 70.4 | 18/20 67.1 |

6 inputs (both sensors):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 2/20 9.4 | 18/20 78.7 | 17/20 75.0 | 18/20 81.9 | 17/20 79.7 | 20/20 93.4 | 20/20 94.7 | 20/20 88.7 | 20/20 87.3 | 20/20 80.2 |
| `[2]` | 7/20 29.4 | 14/20 65.8 | 16/20 74.8 | 19/20 88.7 | 19/20 82.7 | 20/20 92.8 | 20/20 94.4 | 20/20 88.7 | 20/20 93.7 | 20/20 95.8 |
| `[3]` | 6/20 26.9 | 14/20 65.4 | 17/20 80.4 | 20/20 94.4 | 20/20 91.8 | 20/20 95.0 | 20/20 94.9 | 20/20 92.8 | 20/20 95.0 | 20/20 93.7 |

- Does nothing (the level 2 model, 5 inputs, `[]`): 2 of 20; median score 0; the two successes 94.4.
  Java engine: 0 of 20; with a hidden layer 8 of 20 (`[2]`) and 11 of 20 (`[3]`).
- Worst trained cells: 4 inputs `[2]` EXP 60: 11 of 20, successes 73.3 to 86.1; 4 inputs `[3]`
  EXP 60: 12 of 20, 78.6; 4 inputs `[2]` EXP 120: 14 of 20, 78.6.
- Best trained cells: 5 inputs `[]` REW 120: 20 of 20, scores 94.4 to 100; 5 inputs `[3]` REW 240
  and 6 inputs `[2]` REW 240: 20 of 20, 94.4 to 100.
- Score of a successful run over all trained cells: 52.1 to 100.0; 59 of 1511 successful runs score 100.
  Without the hazard sensor nothing passes 86.1 (exact).
- All trained cells: 1511 of 1620 = 93 %, mean score 81.3. Free pack only: 90 %, 77.3.
- By strategy: EXP 83 % (73.2), CAU 98 % (85.0), REW 99 % (85.7). By architecture: `[]` 96 %
  (83.3), `[2]` 92 % (80.0), `[3]` 91 % (80.7).

#### Level 4 "Pathfinder" (section 19)

11 x 8, start (0, 7) heading E, finish (10, 0), tick limit 70, goal sensors silent beyond 4 cells
(Manhattan) of the finish. Minimum 17 ticks. No dead end. Exact search: 100 with 4, 5 and 6
inputs. Reference direct model of section 10: `LOOP` after 6 ticks. Control: the same arriving
models on the same map without the range limit reach the finish 20 of 20 (mean 85.0); with it 7 of
20. Java engine: 18 of 20 (mean 76.5) without the limit, 12 of 20 (mean 51.0) with it.

5 inputs (`hazard_ahead`):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 7/20 29.8 | 15/20 67.0 | 18/20 86.1 | 17/20 83.8 | 17/20 81.2 | 20/20 100.0 | 19/20 95.0 | 17/20 81.1 | 19/20 95.0 | 15/20 75.0 |
| `[2]` | 8/20 34.0 | 15/20 62.9 | 16/20 68.8 | 13/20 58.2 | 14/20 64.8 | 18/20 85.5 | 15/20 74.2 | 14/20 62.5 | 17/20 82.0 | 19/20 95.0 |
| `[3]` | 4/20 17.0 | 16/20 68.0 | 17/20 74.1 | 13/20 64.6 | 14/20 62.1 | 17/20 83.5 | 15/20 73.8 | 15/20 66.3 | 16/20 75.5 | 17/20 85.0 |

4 inputs (no sensor bought):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 11/20 48.2 | 16/20 70.3 | 16/20 73.1 | 15/20 73.8 | 16/20 75.5 | 20/20 100.0 | 19/20 95.0 | 19/20 90.6 | 16/20 79.2 | 18/20 90.0 |
| `[2]` | 7/20 29.8 | 15/20 63.8 | 15/20 64.5 | 16/20 73.2 | 14/20 62.5 | 18/20 81.8 | 18/20 88.5 | 18/20 78.8 | 16/20 77.0 | 19/20 95.0 |
| `[3]` | 10/20 42.5 | 16/20 67.2 | 14/20 61.0 | 16/20 76.9 | 16/20 72.5 | 16/20 77.0 | 17/20 85.0 | 14/20 61.3 | 16/20 74.8 | 18/20 90.0 |

6 inputs (both sensors):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 4/20 17.0 | 16/20 71.9 | 15/20 73.4 | 16/20 77.8 | 19/20 92.8 | 19/20 95.0 | 20/20 99.2 | 15/20 72.8 | 16/20 79.6 | 16/20 79.6 |
| `[2]` | 6/20 25.5 | 16/20 68.0 | 18/20 76.5 | 15/20 66.8 | 15/20 66.8 | 12/20 55.5 | 16/20 74.9 | 16/20 71.0 | 13/20 62.0 | 12/20 60.0 |
| `[3]` | 6/20 25.5 | 16/20 68.0 | 17/20 75.6 | 15/20 74.2 | 14/20 62.5 | 18/20 87.8 | 18/20 90.0 | 13/20 55.6 | 13/20 64.2 | 15/20 75.0 |

- Does nothing (the level 3 model, 5 inputs, `[]`): 7 of 20, successes 85.0, on average 6.2
  revisited cells in a run (the robot wanders). Java engine: 12 of 20 (13 of 20 with 4 inputs, 8 of
  20 with 6), every success 85.0, on average 3.3 revisited cells in a run.
- Worst trained cells: 6 inputs `[2]` CAU 120: 12 of 20; 6 inputs `[3]` REW 60: 13 of 20;
  5 inputs `[2]` EXP 240: 13 of 20. Successes there 77 to 100.
- Best trained cells: 4 or 5 inputs `[]` CAU 120: 20 of 20, every run 100.0; 6 inputs `[]`
  CAU 240: 20 of 20, 85 to 100.
- Score of a successful run over all trained cells: 28.3 to 100.0; 801 of 1309 successful runs score 100.
- All trained cells: 1309 of 1620 = 81 %, mean score 76.1. Free pack only: 78 %, 69.9.
- By strategy: EXP 78 % (70.7), CAU 84 % (80.8), REW 80 % (76.8). By architecture: `[]` 86 %
  (83.5), `[2]` 78 % (71.9), `[3]` 78 % (73.0): the model without a hidden layer learns the blind
  part faster.

#### Level 5 "Traveller" (section 20)

Training on two practice maps, the scored run on a third map; all 10 x 8, start (0, 7) heading E,
finish (9, 0), tick limit 60, minimum 16 ticks each, no dead end. Training rule measured:
start-pose episodes (even index) run on practice map 1; a random-start episode (odd index) draws
one of the two practice maps, then the cell and the heading. Exact search on the scored map: 100
with 4, 5 and 6 inputs. Reference direct model of section 10 on the scored map: finish in 18 ticks, score 91.4
with 4 inputs, 94.4 with 5 and 6; on practice map 1: 88.4 / 83.1 / 69.9; on practice map 2:
91.0 / 100 / 94.4.

5 inputs (`hazard_ahead`):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 0/20 0.0 | 17/20 77.0 | 16/20 73.6 | 12/20 56.7 | 17/20 72.7 | 17/20 72.3 | 16/20 67.6 | 19/20 86.8 | 16/20 71.1 | 19/20 80.7 |
| `[2]` | 0/20 0.0 | 0/20 0.0 | 4/20 18.7 | 15/20 70.8 | 13/20 59.5 | 9/20 40.2 | 9/20 37.4 | 19/20 86.2 | 18/20 84.4 | 19/20 85.9 |
| `[3]` | 1/20 5.0 | 4/20 18.9 | 11/20 51.9 | 17/20 80.3 | 18/20 83.1 | 18/20 81.3 | 17/20 72.9 | 20/20 90.7 | 15/20 70.8 | 18/20 81.1 |

4 inputs (no sensor bought):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 0/20 0.0 | 19/20 86.9 | 16/20 73.2 | 18/20 82.3 | 15/20 68.3 | 15/20 67.8 | 14/20 63.5 | 19/20 86.9 | 18/20 81.0 | 17/20 77.2 |
| `[2]` | 0/20 0.0 | 1/20 4.6 | 6/20 27.4 | 19/20 86.9 | 12/20 54.4 | 9/20 40.9 | 8/20 35.3 | 20/20 91.0 | 15/20 68.3 | 19/20 86.9 |
| `[3]` | 0/20 0.0 | 3/20 13.7 | 11/20 50.3 | 15/20 68.6 | 19/20 85.0 | 14/20 62.4 | 18/20 81.4 | 19/20 86.9 | 18/20 81.5 | 18/20 81.8 |

6 inputs (both sensors):

| Hidden | no training here | EXP 60 | EXP 120 | EXP 240 | CAU 60 | CAU 120 | CAU 240 | REW 60 | REW 120 | REW 240 |
|---|---|---|---|---|---|---|---|---|---|---|
| `[]` | 0/20 0.0 | 19/20 87.3 | 17/20 78.4 | 16/20 75.0 | 18/20 77.9 | 19/20 80.7 | 15/20 64.0 | 19/20 87.4 | 19/20 83.6 | 18/20 76.6 |
| `[2]` | 0/20 0.0 | 3/20 14.0 | 12/20 56.5 | 16/20 75.6 | 14/20 63.5 | 13/20 57.4 | 11/20 46.3 | 19/20 87.8 | 15/20 69.1 | 17/20 73.2 |
| `[3]` | 1/20 5.0 | 2/20 9.4 | 13/20 61.4 | 13/20 61.4 | 18/20 73.6 | 18/20 79.3 | 18/20 75.9 | 19/20 84.9 | 15/20 69.1 | 16/20 71.0 |

- Does nothing (the level 4 model): 0 of 20 with `[]` and `[2]`, 1 of 20 with `[3]`. Java engine: 1
  of 180 over the nine cells (4 inputs, `[]`).
- Worst trained cells: 5 inputs `[2]` EXP 60: 0 of 20; 4 inputs `[2]` EXP 60: 1 of 20; 6 inputs
  `[3]` EXP 60: 2 of 20 (a model with a hidden layer and the most random strategy does not learn
  two maps in 60 episodes).
- Best trained cells: 5 inputs `[3]` REW 60 and 4 inputs `[2]` REW 60: 20 of 20, scores 81.6 to
  94.4; 6 inputs `[2]` REW 60: 19 of 20.
- Score of a successful run over all trained cells: 18.6 to 100.0; one of 1200 successful runs
  scores 100 (the rule of the reference model, set by hand, gives 91.4 with 4 inputs and 94.4 with 5
  or 6).
- All trained cells: 1200 of 1620 = 74 %, mean score 66.8. Free pack only: 71 %, 64.4.
- By strategy: EXP 58 % (54.1), CAU 74 % (65.4), REW 89 % (80.8). By architecture: `[]` 85 %
  (76.2), `[2]` 62 % (56.4), `[3]` 75 % (67.7).
- Controls, `[]` 5 inputs EXP 120: the same models scored on practice map 1: 16 of 20 (66.3); on
  practice map 2: 20 of 20 (100.0); on the scored map: 16 of 20 (73.6). Trained on the scored map
  itself (impossible in the game): 8 of 20 (37.8): the practice maps teach this map better than
  the map does.

#### Across the levels

| | Level 2 (section 12 above) | Level 3 | Level 4 | Level 5 |
|---|---|---|---|---|
| Arriving model, no training (5 inputs `[]`) | 20/20, 91.6 | 2/20 | 7/20 | 0/20 |
| The same on the Java engine | | 0/20 | 12/20 | 0/20 |
| All trained cells: goal share, mean score | 199 of 200, rows 93.5 to 100 | 93 %, 81.3 | 81 %, 76.1 | 74 %, 66.8 |
| Free pack only | | 90 %, 77.3 | 78 %, 69.9 | 71 %, 64.4 |
| Lowest and highest mean of a trained cell | 93.5 to 100 | 43.1 to 96.1 | 55.5 to 100 | 0 to 91.0 |

Observations for tuning, not acted on in version 1.1.0:

- `EXPLORER` is the weakest strategy on all three levels (83, 78, 58 %; Java engine: 79, 73,
  57 %): with epsilon from 1.00 falling over 80 % of a job, a 60-episode job is mostly random moves.
  On levels 1 and 2 this did not show. Changing the profile changes levels 1 and 2 as well, so it
  is left for the pilot.
- More episodes are not always better (EXP 240 below EXP 120 in several rows): each pack starts
  its epsilon schedule again. That is the existing rule "the outcome is not guaranteed to be
  better", now visible.
- The bonus sensor does not help to reach the finish on any of the three maps.

#### Java engine (feature 26)

The same set-up with the real trainer on the real world (`DqnTrainer`, `RoboticsWorld` 1.1.0, the
time limit of a job switched off), measured on JDK 21. Minima, exact search and the reference model
are equal to the prototype's.

No training on the level, goal reached of 20:

| Inputs | Hidden | Level 3 | Level 4 | Level 5 |
|---|---|---|---|---|
| 5 | `[]` | 0 | 12 | 0 |
| 5 | `[2]` | 8 | 8 | 0 |
| 5 | `[3]` | 11 | 7 | 0 |
| 4 | `[]` | 1 | 13 | 1 |
| 4 | `[2]` | 8 | 6 | 0 |
| 4 | `[3]` | 9 | 10 | 0 |
| 6 | `[]` | 0 | 8 | 0 |
| 6 | `[2]` | 9 | 8 | 0 |
| 6 | `[3]` | 9 | 6 | 0 |
| all nine cells | | 55 of 180 | 78 of 180 | 1 of 180 |

| | Level 3 | Level 4 | Level 5 |
|---|---|---|---|
| All trained cells: goal share, mean score | 1491 of 1620 = 92 %, 79.6 | 1294 of 1620 = 80 %, 74.9 | 1205 of 1620 = 74 %, 66.8 |
| Free pack only | 90 %, 76.4 | 79 %, 70.4 | 73 %, 65.3 |
| By strategy, EXP / CAU / REW | 79 / 98 / 99 % | 73 / 84 / 83 % | 57 / 77 / 89 % |
| By architecture, `[]` / `[2]` / `[3]` | 97 / 87 / 92 % | 84 / 77 / 79 % | 83 / 65 / 75 % |
| Lowest and highest mean of a trained cell | 38.7 to 96.1 | 42.5 to 100 | 0 to 91.8 |
| Successful runs that score 100 | 63 of 1491 | 756 of 1294 | 1 of 1205 |

Level 4 does not defeat every model that arrives: 33 of 60 direct models reach its finish without
training, each with 85.0 points, by the habit "forward, left at a wall" of levels 1 to 3 (56 of 60
without the range limit). It is harder than level 3 after training, not before it. `LevelProofTest`
pins three cells (direct model, both sensors, the free pack; arriving / trained of 20):
level 3 0 / 20, level 4 8 / 18, level 5 0 / 19.

Training on level 4 can break a model that passes it untrained: of the 33 direct models, the free
pack loses 10 with `EXPLORER`, 1 with `CAUTIOUS` and 4 with `REWARD_SEEKER`. The earlier version can
be restored for free (section 14).

## 13. Scoring

Formulas of specification section 12.2 with the proposed coefficients (`ScoringPolicy`):
`collisionPenalty = 12`, `dangerPenalty = 6`, `otherPenalty = 3`, `qualityWeight = 0.5`,
`speedWeight = 0.5`.

For a successful scored run with `ticks` game ticks:

```
quality  = max(0, 100 - 12 * collisions - 6 * dangerousDecisions - 3 * otherMistakes)
speed    = min(100, max(0, 100 * theoreticalMinTicks / ticks))
combined = 0.5 * quality + 0.5 * speed
```

For a failed run (`LOOP`, `TICK_LIMIT`): `combined = 0`, quality and speed are absent; the steps
and counters are still stored for the replay. An aborted run has no score at all.

Rounding: quality and speed are each rounded half-up to 3 decimals; combined is computed from the
unrounded quality and speed and then rounded half-up to 3 decimals. Example: 15 ticks on level 2
with no mistake: quality 100.000, speed 100 * 13 / 15 = 86.667, combined 93.333.

Theoretical minimum ticks (`theoreticalMinTicks`): the length of the shortest path from the start
pose to the goal that makes no mistake at all (no wall, no hazard, no revisited cell), found by
breadth-first search over (cell, heading) with the three actions. Level 1: **9**. Level 2: **13**.
Level 3: **16**. Level 4: **17**. Level 5: **16** (the scored map).
Speed counts game ticks of the autonomous run only, never the time a pupil spends preparing.

Best attempt of a level: among the successful attempts of the participant at that level, the first
in this order: higher combined, then higher quality, then fewer ticks, then lower attempt number.
Quality and speed of the level are those of that one attempt.

Levels run, `L` (version 1.1.0). The teacher opens the levels one by one and may finish after any
of them; a participant is ranked over the levels that were run. `L` is derived from the session's
`status` and `stage` and is stored nowhere else:

| Session status | `stage` holds | `L` |
|---|---|---|
| `LOBBY` | 0 | 0 |
| `ACTIVE` | the open level, 1 to 5 | `stage` |
| `FINISHED` | the last level run plus one, 2 to 6 | `stage - 1` |
| `CANCELLED` | the stage at the moment of the cancel, unchanged | `stage` |

Overall score: `(best combined of level 1 + ... + best combined of level L) / L`, a level without a
successful attempt counts 0; rounded half-up to 3 decimals; 0.000 while `L` is 0. The same `L`
serves the preliminary tables, the final table and the participant's own overall score. With two
levels run this is the formula of version 1.0.0, `(level 1 + level 2) / 2`. While level 1 is the
only level run the divisor is 1, and every value of the tables falls when the next level opens.

The three tables (`LeaderboardView`):

| Table | Who is listed | Value | Order (first difference decides) |
|---|---|---|---|
| `overall` | every participant | overall score | higher overall score; higher sum of the best attempts' quality; fewer ticks in total over the best attempts; earlier time at which the participant's latest best attempt finished; earlier join time; participant id |
| `quality` | participants with at least one successful attempt | `(quality of best attempt, level 1 + ... + level L) / L`, a missing level counts 0 | higher value; higher overall score; earlier latest best attempt; earlier join time; participant id |
| `speed` | participants with at least one successful attempt | `(speed of best attempt, level 1 + ... + level L) / L`, a missing level counts 0 | higher value; fewer ticks in total over the best attempts; earlier latest best attempt; earlier join time; participant id |

Positions are 1, 2, 3, ... without shared places. While the session is not finished the table is
marked preliminary. A strategy, the wallet balance and the number of attempts used are not part of
any order. Ratings exist per session only, so sessions that ran different numbers of levels are
never compared.

## 14. Currency

Currency buys training and sensors; it never influences the rating. All values *(first guess)*.

Start budget: **100** coins, granted once when the participant joins (`START_BUDGET`).

Earning rules (`EconomyPolicy`), each grant is idempotent by its key:

| Rule | Coins | When | Idempotency key |
|---|---|---|---|
| Participation | 20 | the first scored attempt of a level is settled as SUCCESS or FAILURE (not ABORTED) | `stage:<n>:participation` |
| First success | 40 | the first successful attempt of a level | `stage:<n>:first-success` |
| Personal best | 15 | a later successful attempt whose combined score is higher than the participant's best of that level | `attempt:<attemptId>:best` |
| Bonus item | 10 | per bonus cell collected in a scored attempt, once per cell and level | `stage:<n>:bonus:<bonusId>` |

A failed attempt still earns the participation grant once, so nobody is left without a way to go
on. The most a participant can have earned by the end of level 1 is 100 + 20 + 40 + 15 + 15 = 190;
a typical one-success participant has 160. Level 2 can add at most 20 + 40 + 15 + 15 + 20 = 110,
and so can each of the levels 3, 4 and 5 (two bonus cells on every scored map).

Shop catalogue (`UpgradeDefinition`):

| Key | Kind | Price | Sold at level | Effect | Limit |
|---|---|---|---|---|---|
| `train.demo` | `TRAINING_PACK` | 0 | 1 | 30 training episodes, strategy `EXPLORER` | 3 per level |
| `train.starter` | `TRAINING_PACK` | 0 | 3, 4, 5 | 60 training episodes, any strategy of the level | 1 per level |
| `train.small` | `TRAINING_PACK` | 30 | 2, 3, 4, 5 | 30 training episodes | none |
| `train.medium` | `TRAINING_PACK` | 50 | 2, 3, 4, 5 | 60 training episodes | none |
| `train.large` | `TRAINING_PACK` | 80 | 2, 3, 4, 5 | 120 training episodes | none |
| `sensor.hazard_ahead` | `SENSOR` | 40 | 2, 3, 4, 5 | adds the input `hazard_ahead` | once per participant |
| `sensor.bonus_side` | `SENSOR` | 30 | 2, 3, 4, 5 | adds the input `bonus_side` | once per participant |

`train.starter` (version 1.1.0) is free because most models that arrive at level 3 or level 5, and
about half of those that arrive at level 4, fail there without training (section 12.1, "Java
engine"): a participant without coins must still be able to retrain. A sensor bought at an earlier
level stays an input of the model on every later level.

Every pack continues from the current model and produces a new model version; the outcome is not
guaranteed to be better. Restoring an earlier model version is free and is not a shop item.
Nothing can be bought during a running scored attempt, during another training job, during the
global pause, after the level was closed, or without enough coins.

## 15. Limits

| Limit | Value |
|---|---|
| Levels of the world | 5; a session runs the first 1 to 5 of them (section 13) |
| Scored attempts per level | 3 |
| Steps of a scored run | 30 (level 1), 50 (level 2), 60 (level 3), 70 (level 4), 60 (level 5) |
| Steps of a training episode | the level's `tickLimit` |
| Episodes per training job (`maxEpisodesPerJob`) | 120 (the schema allows up to 500 for later worlds) |
| Wall-clock time of a training job, pauses excluded (`timeLimitMs`) *(first guess)* | 20 000 ms; when it is used up the job completes with the episodes done, or fails with `TIME_LIMIT` and a refund when none was done |
| Progress message | every 5 episodes (`progressEveryEpisodes`) |
| Checkpoint | every 10 episodes and at every stop (`checkpointEveryEpisodes`) |
| Unfinished training jobs per participant | 1 |
| Running scored attempts per participant | 1 |
| Inputs of a model | 4 to 6 |
| Hidden layers, neurons per hidden layer | 0 or 1 layer; 2 or 3 neurons |
| Weight and bias range | -1..+1, editor step 0.05 |

## 16. JSON shapes of this world

`scene` (in `WorldLevelViewDto.scene`, `AttemptReplay.scene`) and `EnvironmentStateDto.data` for
`GRID_NAVIGATION`:

```ts
type Heading = 'N' | 'E' | 'S' | 'W';

interface GridCell {
  x: number;
  y: number;
}

/** Render data of a level's scored variant, or of one practice map inside `practiceScenes`. */
interface GridScene {
  width: number;
  height: number;
  /** The map as text rows without spaces, using the legend of section 1. */
  rows: string[];
  start: { x: number; y: number; heading: Heading };
  goal: GridCell;
  walls: GridCell[];
  hazards: GridCell[];
  /** Bonus cells with their stable ids, in reading order (`b1`, `b2`, ...). */
  bonuses: Array<{ id: string; x: number; y: number }>;
  /**
   * Version 1.1.0, level 4 only: the goal sensors read 0 while the Manhattan distance to `goal` is
   * greater than this number (section 4). Absent: no range.
   */
  goalSensorRange?: number;
  /**
   * Version 1.1.0, level 5 only: the practice maps of training in their order (practice map 1, then
   * 2; section 9), each with the eight keys above and without `practiceScenes`. Absent: training
   * runs on this map.
   */
  practiceScenes?: GridScene[];
}

/** `EnvironmentStateDto.data` of this world. */
interface GridState {
  mode: 'TRAINING' | 'SCORED';
  x: number;
  y: number;
  heading: Heading;
  /** Ids of the bonuses collected so far, in the order they were collected. */
  collectedBonusIds: string[];
  /** Cell indexes (`y * width + x`) in the order they were first entered; the start cell is first. */
  visited: number[];
  /** Mistake counters of the run so far. */
  collisions: number;
  dangerousDecisions: number;
  otherMistakes: number;
  /**
   * SCORED mode only, otherwise empty: codes of the full states the run has been in, for the loop rule.
   * Code = ((y * width + x) * 4 + headingIndex) * 2^bonusCount + bonusMask, where bit i of bonusMask is
   * set when bonus number i + 1 is collected.
   */
  seen: number[];
  /**
   * Version 1.1.0: the map the state is on. 0 or absent: the scored map; 1 or 2: the practice map
   * of that number (TRAINING mode on level 5 only). The adapter leaves the key out on the scored
   * map, so the states of levels 1 to 4 and every scored state keep their 1.0.0 shape.
   */
  map?: number;
}
```

`collectedRewardIds(state)` returns `collectedBonusIds`.

## 17. The manifest

The complete `WorldManifest` of `robotics` 1.1.0 as stored in `world_modules.manifest` (field
names are the record components of `docs/architecture.md` section c.1). Texts shown to pupils are
written in the interface language by feature 03; the English texts here fix their meaning.

```json
{
  "key": "robotics",
  "version": "1.1.0",
  "title": "Robotics",
  "description": "A robot finds its way across a map to the finish, avoiding walls and danger zones.",
  "type": "GRID_NAVIGATION",
  "observations": [
    {"key": "wall_ahead", "title": "Wall ahead", "description": "1 when the next cell ahead is a wall or the edge of the map.", "min": 0, "max": 1, "base": true},
    {"key": "goal_ahead", "title": "Finish in front", "description": "1 when the finish is somewhere in front of the robot.", "min": 0, "max": 1, "base": true},
    {"key": "goal_left", "title": "Finish to the left", "description": "1 when the finish is to the left of the robot.", "min": 0, "max": 1, "base": true},
    {"key": "goal_right", "title": "Finish to the right", "description": "1 when the finish is to the right of the robot.", "min": 0, "max": 1, "base": true},
    {"key": "hazard_ahead", "title": "Danger ahead", "description": "1 when the next cell ahead is a danger zone.", "min": 0, "max": 1, "base": false},
    {"key": "bonus_side", "title": "Bonus beside", "description": "-1 when a bonus lies in the cell to the left, 1 when to the right, 0 when neither.", "min": -1, "max": 1, "base": false}
  ],
  "actions": [
    {"key": "MOVE_FORWARD", "title": "Forward", "description": "Go one cell straight ahead."},
    {"key": "MOVE_LEFT", "title": "Left", "description": "Turn left and go one cell."},
    {"key": "MOVE_RIGHT", "title": "Right", "description": "Turn right and go one cell."}
  ],
  "levels": [
    {
      "stageNo": 1,
      "name": "Architect",
      "maxAttempts": 3,
      "tickLimit": 30,
      "tickIntervalMs": 400,
      "baseObservationKeys": ["wall_ahead", "goal_ahead", "goal_left", "goal_right"],
      "allowedArchitectures": [[], [2], [3]],
      "defaultArchitecture": [],
      "editableWeightSelectors": [],
      "availableUpgradeKeys": ["train.demo"],
      "allowedStrategies": ["EXPLORER"],
      "challengeSeed": 1001
    },
    {
      "stageNo": 2,
      "name": "Trainer",
      "maxAttempts": 3,
      "tickLimit": 50,
      "tickIntervalMs": 350,
      "baseObservationKeys": ["wall_ahead", "goal_ahead", "goal_left", "goal_right"],
      "allowedArchitectures": [[], [2], [3]],
      "defaultArchitecture": [],
      "editableWeightSelectors": ["w:*:*:*", "b:*:*"],
      "availableUpgradeKeys": ["train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side"],
      "allowedStrategies": ["EXPLORER", "CAUTIOUS", "REWARD_SEEKER"],
      "challengeSeed": 2002
    },
    {
      "stageNo": 3,
      "name": "Navigator",
      "maxAttempts": 3,
      "tickLimit": 60,
      "tickIntervalMs": 300,
      "baseObservationKeys": ["wall_ahead", "goal_ahead", "goal_left", "goal_right"],
      "allowedArchitectures": [[], [2], [3]],
      "defaultArchitecture": [],
      "editableWeightSelectors": ["w:*:*:*", "b:*:*"],
      "availableUpgradeKeys": ["train.starter", "train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side"],
      "allowedStrategies": ["EXPLORER", "CAUTIOUS", "REWARD_SEEKER"],
      "challengeSeed": 3003
    },
    {
      "stageNo": 4,
      "name": "Pathfinder",
      "maxAttempts": 3,
      "tickLimit": 70,
      "tickIntervalMs": 300,
      "baseObservationKeys": ["wall_ahead", "goal_ahead", "goal_left", "goal_right"],
      "allowedArchitectures": [[], [2], [3]],
      "defaultArchitecture": [],
      "editableWeightSelectors": ["w:*:*:*", "b:*:*"],
      "availableUpgradeKeys": ["train.starter", "train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side"],
      "allowedStrategies": ["EXPLORER", "CAUTIOUS", "REWARD_SEEKER"],
      "challengeSeed": 4004
    },
    {
      "stageNo": 5,
      "name": "Traveller",
      "maxAttempts": 3,
      "tickLimit": 60,
      "tickIntervalMs": 300,
      "baseObservationKeys": ["wall_ahead", "goal_ahead", "goal_left", "goal_right"],
      "allowedArchitectures": [[], [2], [3]],
      "defaultArchitecture": [],
      "editableWeightSelectors": ["w:*:*:*", "b:*:*"],
      "availableUpgradeKeys": ["train.starter", "train.small", "train.medium", "train.large", "sensor.hazard_ahead", "sensor.bonus_side"],
      "allowedStrategies": ["EXPLORER", "CAUTIOUS", "REWARD_SEEKER"],
      "challengeSeed": 5005
    }
  ],
  "rewardPolicy": {
    "outcomes": [
      {"key": "GOAL", "category": "GOAL", "reward": 1.0},
      {"key": "STEP", "category": "NEUTRAL", "reward": -0.02},
      {"key": "PROGRESS", "category": "NEUTRAL", "reward": 0.05},
      {"key": "REGRESS", "category": "NEUTRAL", "reward": -0.05},
      {"key": "COLLISION", "category": "COLLISION", "reward": -0.3},
      {"key": "HAZARD", "category": "DANGER", "reward": -0.3},
      {"key": "REVISIT", "category": "OTHER_MISTAKE", "reward": -0.05},
      {"key": "BONUS", "category": "BONUS", "reward": 0.2}
    ]
  },
  "scoringPolicy": {"collisionPenalty": 12, "dangerPenalty": 6, "otherPenalty": 3, "qualityWeight": 0.5, "speedWeight": 0.5},
  "strategies": [
    {
      "strategy": "EXPLORER",
      "title": "Explorer",
      "description": "Tries random moves more often and for longer. Sees more situations, makes more mistakes while learning.",
      "epsilonStart": 1.0, "epsilonEnd": 0.15, "epsilonDecayFraction": 0.8,
      "collisionMultiplier": 1.0, "dangerMultiplier": 1.0, "bonusMultiplier": 1.0
    },
    {
      "strategy": "CAUTIOUS",
      "title": "Cautious",
      "description": "Collisions and danger zones cost twice as much or more during training. Learns to keep away from risk; the route may get longer.",
      "epsilonStart": 0.6, "epsilonEnd": 0.05, "epsilonDecayFraction": 0.5,
      "collisionMultiplier": 2.0, "dangerMultiplier": 2.5, "bonusMultiplier": 1.0
    },
    {
      "strategy": "REWARD_SEEKER",
      "title": "Reward seeker",
      "description": "Bonus items are worth three times more during training. Learns to pick them up, sometimes at the price of a longer route.",
      "epsilonStart": 0.6, "epsilonEnd": 0.05, "epsilonDecayFraction": 0.5,
      "collisionMultiplier": 1.0, "dangerMultiplier": 1.0, "bonusMultiplier": 3.0
    }
  ],
  "economy": {"startBudget": 100, "attemptParticipationGrant": 20, "firstSuccessGrant": 40, "personalBestGrant": 15, "bonusGrant": 10},
  "upgrades": [
    {"key": "train.demo", "kind": "TRAINING_PACK", "title": "Demo training", "description": "30 free training episodes. The result is not guaranteed to be better.", "price": 0, "stages": [1], "episodes": 30, "observationKey": null, "maxPurchasesPerStage": 3},
    {"key": "train.starter", "kind": "TRAINING_PACK", "title": "Starter training", "description": "60 free training episodes, once per level. The result is not guaranteed to be better.", "price": 0, "stages": [3, 4, 5], "episodes": 60, "observationKey": null, "maxPurchasesPerStage": 1},
    {"key": "train.small", "kind": "TRAINING_PACK", "title": "Short training", "description": "30 training episodes. The result is not guaranteed to be better.", "price": 30, "stages": [2, 3, 4, 5], "episodes": 30, "observationKey": null, "maxPurchasesPerStage": null},
    {"key": "train.medium", "kind": "TRAINING_PACK", "title": "Training", "description": "60 training episodes. The result is not guaranteed to be better.", "price": 50, "stages": [2, 3, 4, 5], "episodes": 60, "observationKey": null, "maxPurchasesPerStage": null},
    {"key": "train.large", "kind": "TRAINING_PACK", "title": "Long training", "description": "120 training episodes. The result is not guaranteed to be better.", "price": 80, "stages": [2, 3, 4, 5], "episodes": 120, "observationKey": null, "maxPurchasesPerStage": null},
    {"key": "sensor.hazard_ahead", "kind": "SENSOR", "title": "Danger sensor", "description": "A new input: is there a danger zone ahead. Its weights start at 0, so train or tune the model after buying.", "price": 40, "stages": [2, 3, 4, 5], "episodes": null, "observationKey": "hazard_ahead", "maxPurchasesPerStage": 1},
    {"key": "sensor.bonus_side", "kind": "SENSOR", "title": "Bonus sensor", "description": "A new input: is there a bonus in the cell to the left or right. Its weights start at 0, so train or tune the model after buying.", "price": 30, "stages": [2, 3, 4, 5], "episodes": null, "observationKey": "bonus_side", "maxPurchasesPerStage": 1}
  ],
  "trainingDefaults": {
    "algorithmKey": "dqn-simple",
    "learningRate": 0.05,
    "gamma": 0.9,
    "replayCapacity": 2000,
    "batchSize": 16,
    "targetSyncEvery": 50,
    "learnStartTransitions": 32,
    "huberDelta": 1.0,
    "parameterClip": 1.0,
    "initWeightRange": 0.5,
    "randomStartEvery": 2
  },
  "trainingLimits": {"maxEpisodesPerJob": 120, "timeLimitMs": 20000, "progressEveryEpisodes": 5, "checkpointEveryEpisodes": 10},
  "weightStep": 0.05,
  "presenterNotes": [
    "Level 1: ask who chose which architecture and compare results. More neurons did not win by themselves.",
    "Pause before level 2: show one pupil's weights and a decision with 'show the math'.",
    "Level 2: a robot without the danger sensor cannot learn to avoid danger zones. Why?",
    "Level 3: a brain trained for one map fails on another. Retrain it and give it the sensor it needs.",
    "Level 4: far from the finish the goal sensors are silent. What does the robot do when it senses nothing? Its biases decide.",
    "Level 5: the robot trains on two practice maps and is scored on a third. Training data against a test: memorising a route does not help.",
    "Three kinds of numbers: training reward teaches the robot, coins buy training, rating points decide the table."
  ],
  "cta": null,
  "assets": {}
}
```

The maps are not part of the manifest: they belong to the adapter code (`worlds.robotics`) and are
covered by `environmentDigest`. A change of a map is a new world version. The same holds for the
goal-sensor range of level 4 and the practice maps of level 5: adapter data, in the digest
(section 3), shown to clients through `scene` (section 16).

## 18. Level 3 "Navigator": map and seed

Version 1.1.0. Idea: a brain trained for one map fails on another: retrain it, and give it the
sensor it needs. Existing rules only.

Grid 10 x 8. Start (0, 7) heading `E`. Goal (9, 0). Challenge seed `3003`.

```
     x  0 1 2 3 4 5 6 7 8 9
y 0     . . . . . # . . . G
y 1     . . . . . . . . . .
y 2     . . . # . # . . . *
y 3     # . # . . . . # . .
y 4     . . # . . # . # . .
y 5     . . . . ! # . # . .
y 6     . . # . * . . # . .
y 7     S ! . . . # . ! . .
```

Walls: (5, 0), (3, 2), (5, 2), (0, 3), (2, 3), (7, 3), (2, 4), (5, 4), (7, 4), (5, 5), (7, 5),
(2, 6), (7, 6), (5, 7). Hazards: (4, 5), (1, 7), (7, 7). Bonuses in reading order: `b1` at (9, 2),
`b2` at (4, 6). Tick limit 60. Theoretical minimum: **16 ticks** (the shortest path through hazards
is not shorter). No free cell has walls on three sides.

## 19. Level 4 "Pathfinder": map, seed and the range of the goal sensors

Version 1.1.0. Idea: the goal sensors work only near the finish; far away all three are 0 and the
robot does what its biases and its wall weight say. One new rule: the goal-sensor range `R = 4` of
section 4.

Grid 11 x 8. Start (0, 7) heading `E`. Goal (10, 0). Challenge seed `4004`.

```
     x  0 1 2 3 4 5 6 7 8 9 10
y 0     . . . . # . ! . # . G
y 1     . # # ! # . # . . . .
y 2     . . # . . . . . . . .
y 3     # . . . . . # . ! * .
y 4     . . . # . . # * . # #
y 5     . # # . . . . . # . .
y 6     . . . . # # # . . . .
y 7     S . . . . . . . # . .
```

Walls: (4, 0), (8, 0), (1, 1), (2, 1), (4, 1), (6, 1), (2, 2), (0, 3), (6, 3), (3, 4), (6, 4),
(9, 4), (10, 4), (1, 5), (2, 5), (8, 5), (4, 6), (5, 6), (6, 6), (8, 7). Hazards: (6, 0), (3, 1),
(8, 3). Bonuses in reading order: `b1` at (9, 3), `b2` at (7, 4). Tick limit 70. Theoretical
minimum: **17 ticks** (the shortest path through hazards is not shorter). No free cell has walls
on three sides. The goal sensors are silent on every cell farther than 4 cells (Manhattan) from
the goal, which is most of the route: at the start the distance is 17.

## 20. Level 5 "Traveller": scored map, practice maps and seed

Version 1.1.0. Idea: the robot trains on two practice maps and is scored on a third map it never
trained on: training data against a test. Existing step rules; new is the practice-map rule of
section 9. The three maps are 10 x 8 with start (0, 7) heading `E` and goal (9, 0). Challenge seed
`5005`. Tick limit 60 on all three.

Scored map:

```
     x  0 1 2 3 4 5 6 7 8 9
y 0     . * . . . . . . . G
y 1     . . . . . # # . . .
y 2     ! . . . . . . . . .
y 3     # . . . . . . . ! .
y 4     . . # # # . # # . .
y 5     . # ! . # . # # . #
y 6     . . . . . . # # . .
y 7     S . . . . . * . . .
```

Walls: (5, 1), (6, 1), (0, 3), (2, 4), (3, 4), (4, 4), (6, 4), (7, 4), (1, 5), (4, 5), (6, 5),
(7, 5), (9, 5), (6, 6), (7, 6). Hazards: (0, 2), (8, 3), (2, 5). Bonuses in reading order: `b1` at
(1, 0), `b2` at (6, 7).

Practice map 1:

```
     x  0 1 2 3 4 5 6 7 8 9
y 0     # . . . . . . . . G
y 1     . * . . . . # . # .
y 2     . # . . # . ! ! ! .
y 3     . . # . # . . . . #
y 4     . . . . . . . . . .
y 5     . . . # # . . # # .
y 6     . # # . . . . . . .
y 7     S . . . . ! . . * #
```

Walls: (0, 0), (6, 1), (8, 1), (1, 2), (4, 2), (2, 3), (4, 3), (9, 3), (3, 5), (4, 5), (7, 5),
(8, 5), (1, 6), (2, 6), (9, 7). Hazards: (6, 2), (7, 2), (8, 2), (5, 7). Bonuses: `b1` at (1, 1),
`b2` at (8, 7).

Practice map 2:

```
     x  0 1 2 3 4 5 6 7 8 9
y 0     ! . . # # . . . . G
y 1     . # . . . . . . * .
y 2     . . # . . # . * . !
y 3     # . . . ! . . . # .
y 4     . . . # ! . . . # .
y 5     . # . . . # . . . .
y 6     . . . # . # . . . .
y 7     S . . ! . # . . # #
```

Walls: (3, 0), (4, 0), (1, 1), (2, 2), (5, 2), (0, 3), (8, 3), (3, 4), (8, 4), (1, 5), (5, 5),
(3, 6), (5, 6), (5, 7), (8, 7), (9, 7). Hazards: (0, 0), (9, 2), (4, 3), (4, 4), (3, 7). Bonuses:
`b1` at (8, 1), `b2` at (7, 2).

Theoretical minimum: **16 ticks** on each of the three maps (the shortest path through hazards is
not shorter); the minimum of the level (`theoreticalMinTicks`, `WorldLevelViewDto`) is that of the
scored map. No free cell of any of the three maps has walls on three sides. Bonuses and hazards of
a practice map act in training only: coins and scores come from scored runs, which never use a
practice map.
