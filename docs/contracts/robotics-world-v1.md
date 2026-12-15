# Robotics pilot world, version 1.0.0 (numbers)

World key `robotics`, version `1.0.0`, type `GRID_NAVIGATION`. Implemented by
`feature/03-game-core-robotics` in `ua.nure.neurorobot.worlds.robotics` behind the `WorldAdapter`
port of `docs/architecture.md` section c.1. Every price, coefficient, limit and hyperparameter of
this file lives in the world manifest (`world_modules.manifest`, section 17 below), never in engine
code: changing one is a new manifest version. The two maps are data of the adapter package.

How firm the numbers are:

- **Fixed by the specification:** two levels, at most 3 scored attempts per level, three strategies,
  quality and speed weigh 50/50, the best attempt of a level counts as a whole.
- **Proposed by the specification and taken as proposed:** robotics as the pilot world, the
  coefficients 12 / 6 / 3, speed measured in game ticks, score 0 for a failed attempt, the
  tie-break order, the weight range -1..+1, simplified DQN.
- **First guesses of this contract, to be tuned by features 02 and 03:** everything marked
  *(first guess)* below. They were chosen with a throwaway numpy prototype (section 12), not with
  the Java engine and not with pupils.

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

Variants: each level has exactly one scored variant in version 1.0.0.
`createChallengeSeed(sessionSeed, stage, attemptNo)` returns the level's challenge seed for every
session and every attempt number, so all participants and all attempts of a level see the same
map. The variant is `seed mod (number of variants)`, which is 0. The environment itself uses no
randomness in `SCORED` mode. In `TRAINING` mode the seed chooses the start pose of
random-start episodes (section 9).

`environmentDigest(seed, stage)` is the SHA-256 (hex) of the UTF-8 string
`robotics|1.0.0|<stage>|<variant>|<rows joined by "/" without spaces>|<start heading>|<tickLimit>|rules-1`,
for level 1: `robotics|1.0.0|1|0|.....G/.#..../...#../...#../S.....|E|30|rules-1`.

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

| | Level 1 | Level 2 |
|---|---|---|
| Success | the robot enters the goal cell (`GOAL`) | same |
| Failure in a scored run | `LOOP` or `TICK_LIMIT` | same |
| End of a training episode | `GOAL` or `TICK_LIMIT` (no loop rule: exploration repeats states on purpose) | same |
| `tickLimit` (also the maximum steps of a training episode) *(first guess)* | 30 | 50 |
| `tickIntervalMs`, server pace of a scored run *(first guess)* | 400 | 350 |
| Longest possible scored run | 12 s | 17.5 s |
| `maxAttempts` | 3 | 3 |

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
Level 2 allows all three.

Start pose of training episodes: `randomStartEvery = 2`. Episodes with an even 0-based index start
from the level's start pose; episodes with an odd index start from a random free cell that is not
the goal, with a random heading, both drawn from the generator seeded with the episode seed. The
map of training is the scored map of the level.

Clarification (orchestrator, 10 Dec 2026): the trainer, not the world, applies `randomStartEvery`.
`WorldAdapter.initialState(seed, stage, TRAINING)` returns the level's start pose when `seed == 0`
and a random pose drawn from the generator seeded with `seed` for every other value. The trainer
passes 0 for start-pose episodes and a non-zero episode seed for random-start episodes (an episode
seed that derives to 0 is replaced by 1).

## 10. Architectures

| | Level 1 | Level 2 |
|---|---|---|
| Inputs | the 4 base keys | the 4 base keys plus bought sensors (4 to 6) |
| Outputs | 3 (section 5) | 3 |
| `allowedArchitectures` (hidden layers) | `[]`, `[2]`, `[3]` | `[]`, `[2]`, `[3]` |
| `defaultArchitecture` (model created at join) | `[]` | (inherited from level 1) |
| Hidden activation | `TANH` | `TANH` |
| Output activation | `LINEAR` (Q-values) | `LINEAR` |
| `editableWeightSelectors` | none (no manual edits) | `w:*:*:*`, `b:*:*` (every weight and bias) |
| Parameter count for 4 inputs | `[]`: 12 weights + 3 biases; `[2]`: 14 + 5; `[3]`: 21 + 6 | same; each bought sensor adds one weight per neuron of the first layer |

Rules:

- Changing the architecture creates a new version with fresh parameters: weights uniform in
  -0.5..+0.5, biases 0. The generator is seeded with the first 8 bytes (big-endian) of
  SHA-256(`<participantId>:model:<revision>`), reduced to 53 bits, so the same participant and
  revision always give the same weights. Earlier versions stay available for comparison and rollback.
- The level 2 model is the level 1 current model, unchanged.
- A sensor upgrade appends its key to the model's `observationKeys` (manifest order is kept) and
  adds a zero weight per first-layer neuron: behaviour is identical until training or a manual edit.
- Every weight and bias is always within -1..+1; the editor's step is 0.05.
- A rollback target must have an architecture the current level allows; its inputs may be fewer
  than the sensors owned (the run then simply ignores the extra sensors).

Solvability, stated honestly. Both maps are solved without any mistake by a direct model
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
Speed counts game ticks of the autonomous run only, never the time a pupil spends preparing.

Best attempt of a level: among the successful attempts of the participant at that level, the first
in this order: higher combined, then higher quality, then fewer ticks, then lower attempt number.
Quality and speed of the level are those of that one attempt.

Overall score: `(best combined of level 1 + best combined of level 2) / 2`, a level without a
successful attempt counts 0; rounded half-up to 3 decimals.

The three tables (`LeaderboardView`):

| Table | Who is listed | Value | Order (first difference decides) |
|---|---|---|---|
| `overall` | every participant | overall score | higher overall score; higher sum of the best attempts' quality; fewer ticks in total over the best attempts; earlier time at which the participant's latest best attempt finished; earlier join time; participant id |
| `quality` | participants with at least one successful attempt | `(quality of best attempt, level 1 + level 2) / 2`, a missing level counts 0 | higher value; higher overall score; earlier latest best attempt; earlier join time; participant id |
| `speed` | participants with at least one successful attempt | `(speed of best attempt, level 1 + level 2) / 2`, a missing level counts 0 | higher value; fewer ticks in total over the best attempts; earlier latest best attempt; earlier join time; participant id |

Positions are 1, 2, 3, ... without shared places. While the session is not finished the table is
marked preliminary. A strategy, the wallet balance and the number of attempts used are not part of
any order.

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
a typical one-success participant has 160. Level 2 can add at most 20 + 40 + 15 + 15 + 20 = 110.

Shop catalogue (`UpgradeDefinition`):

| Key | Kind | Price | Sold at level | Effect | Limit |
|---|---|---|---|---|---|
| `train.demo` | `TRAINING_PACK` | 0 | 1 | 30 training episodes, strategy `EXPLORER` | 3 per level |
| `train.small` | `TRAINING_PACK` | 30 | 2 | 30 training episodes | none |
| `train.medium` | `TRAINING_PACK` | 50 | 2 | 60 training episodes | none |
| `train.large` | `TRAINING_PACK` | 80 | 2 | 120 training episodes | none |
| `sensor.hazard_ahead` | `SENSOR` | 40 | 2 | adds the input `hazard_ahead` | once |
| `sensor.bonus_side` | `SENSOR` | 30 | 2 | adds the input `bonus_side` | once |

Every pack continues from the current model and produces a new model version; the outcome is not
guaranteed to be better. Restoring an earlier model version is free and is not a shop item.
Nothing can be bought during a running scored attempt, during another training job, during the
global pause, after the level was closed, or without enough coins.

## 15. Limits

| Limit | Value |
|---|---|
| Scored attempts per level | 3 |
| Steps of a scored run | 30 (level 1), 50 (level 2) |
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

/** Render data of a level's scored variant. */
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
}
```

`collectedRewardIds(state)` returns `collectedBonusIds`.

## 17. The manifest

The complete `WorldManifest` of `robotics` 1.0.0 as stored in `world_modules.manifest` (field
names are the record components of `docs/architecture.md` section c.1). Texts shown to pupils are
written in the interface language by feature 03; the English texts here fix their meaning.

```json
{
  "key": "robotics",
  "version": "1.0.0",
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
    {"key": "train.small", "kind": "TRAINING_PACK", "title": "Short training", "description": "30 training episodes. The result is not guaranteed to be better.", "price": 30, "stages": [2], "episodes": 30, "observationKey": null, "maxPurchasesPerStage": null},
    {"key": "train.medium", "kind": "TRAINING_PACK", "title": "Training", "description": "60 training episodes. The result is not guaranteed to be better.", "price": 50, "stages": [2], "episodes": 60, "observationKey": null, "maxPurchasesPerStage": null},
    {"key": "train.large", "kind": "TRAINING_PACK", "title": "Long training", "description": "120 training episodes. The result is not guaranteed to be better.", "price": 80, "stages": [2], "episodes": 120, "observationKey": null, "maxPurchasesPerStage": null},
    {"key": "sensor.hazard_ahead", "kind": "SENSOR", "title": "Danger sensor", "description": "A new input: is there a danger zone ahead. Its weights start at 0, so train or tune the model after buying.", "price": 40, "stages": [2], "episodes": null, "observationKey": "hazard_ahead", "maxPurchasesPerStage": 1},
    {"key": "sensor.bonus_side", "kind": "SENSOR", "title": "Bonus sensor", "description": "A new input: is there a bonus in the cell to the left or right. Its weights start at 0, so train or tune the model after buying.", "price": 30, "stages": [2], "episodes": null, "observationKey": "bonus_side", "maxPurchasesPerStage": 1}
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
    "Three kinds of numbers: training reward teaches the robot, coins buy training, rating points decide the table."
  ],
  "cta": null,
  "assets": {}
}
```

The maps are not part of the manifest: they belong to the adapter code (`worlds.robotics`) and are
covered by `environmentDigest`. A change of a map is a new world version.
