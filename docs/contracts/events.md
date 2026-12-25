# NeuroRobot realtime contract (STOMP over WebSocket)

Frozen with `openapi.yaml`. Type names used below (`SessionSnapshot`, `ParticipantDto`,
`StageProgressDto`, `TrainingJobDto`, `TrainingSummaryDto`, `AttemptDto`, `AttemptStepDto`,
`PlayerScoresDto`, `LeaderboardView`, `ModelOrigin`, `TrainingJobStatus`, `PresentationDto`) are the schemas of
`openapi.yaml` with the same names. Source: specification sections 16.4, 21.1, 21.2.

The socket only announces changes. The authoritative state is always REST:
`GET /api/v1/player/me/snapshot`, `GET /api/v1/admin/sessions/{id}/dashboard`,
`GET /api/v1/screen/{id}/leaderboard`, `GET /api/v1/screen/{id}/session`.

## 1. Endpoint and connection

| Item | Value |
|---|---|
| URL | `wss://<host>/ws?role=player` or `role=admin` or `role=screen` (native WebSocket, no SockJS) |
| Sub-protocol | STOMP 1.2 (`v12.stomp`) |
| Authentication | at the HTTP handshake, by the cookie of the stated role: `nr_player`, `nr_admin`, `nr_screen`. A browser may hold all three; `role` says which one this connection uses. No cookie, an invalid cookie or a missing `role` gives HTTP 401 on the handshake |
| Origin | only the configured public origin is accepted (403 otherwise) |
| Principal name | player: `participantId`; admin: `adminId`; screen: `screen:<sessionId>` |
| Heart-beat | `10000,10000` (both directions, milliseconds) |
| Broker | Spring simple in-memory broker, prefixes `/topic` and `/queue`, user prefix `/user`, publish order preserved (`setPreservePublishOrder(true)`) |
| Inbound `SEND` | never accepted. Every command goes through REST. A `SEND` frame is answered with an `ERROR` frame when deliverable, then the connection is closed |
| Frame limit | 64 KiB per frame from the client; server messages are not limited (`leaderboard.updated` reaches about 69 KB with 40 participants, five levels and 20-letter names of 3-byte letters; about 65 KB with Cyrillic names) |
| Token loss | when a cookie is revoked (logout, recovery on another device, screen token rotation, session purge) the server closes the socket of that principal |

## 2. Destinations and who may subscribe

`{sessionId}` is the session UUID.

| Destination | Audience | Player | Admin | Screen |
|---|---|---|---|---|
| `/topic/session.{sessionId}` | everyone in the session | own session only | sessions the admin owns | own session only |
| `/user/queue/player` | one participant | yes (own queue) | no | no |
| `/topic/admin.{sessionId}` | the teacher | no | sessions the admin owns | no |
| `/topic/screen.{sessionId}` | the projector | no | no | own session only |

Rules, checked on every `SUBSCRIBE` frame by an inbound channel interceptor:

- a player may subscribe only to `/topic/session.{its sessionId}` and `/user/queue/player`;
- an admin may subscribe only to `/topic/session.{id}` and `/topic/admin.{id}` of a session whose
  `admin_id` is this admin;
- a screen may subscribe only to `/topic/session.{its sessionId}` and `/topic/screen.{its sessionId}`;
- any other destination, including a literal `/user/{name}/...` path and wildcard patterns, is
  refused: an `ERROR` frame when deliverable, then the connection is closed.

## 3. Envelope

Every message body is one JSON object:

```ts
interface EventEnvelope<TType extends string, TData> {
  /** UUID of this event. Unique; use it only to drop duplicates. */
  id: string;
  /** Event name, see section 4. */
  type: TType;
  /** Publication time, ISO-8601 UTC, server clock. */
  at: string;
  /** `game_sessions.state_version` at publication (`SessionSnapshot.version`). */
  sessionVersion: number;
  /** Typed payload, see section 4. */
  data: TData;
}
```

STOMP headers of a `MESSAGE` frame: `content-type: application/json`, and `event-type` with the
same value as `type` (so that a client can route before parsing).

## 4. Events

One row per event of specification section 21.1.

| `type` | Destination(s) | Published by module | When |
|---|---|---|---|
| `session.updated` | `/topic/session.{sessionId}` | `sessions` | session started; next stage unlocked |
| `session.paused` | `/topic/session.{sessionId}` | `sessions` | global pause |
| `session.resumed` | `/topic/session.{sessionId}` | `sessions` | pause ended |
| `session.finished` | `/topic/session.{sessionId}` | `sessions` | session finished or cancelled |
| `participant.status` | `/topic/admin.{sessionId}` | `participants` | joined, recovered, ready or not, waiting, online or offline |
| `model.updated` | `/user/queue/player`, `/topic/admin.{sessionId}` | `models` | a new model version became current |
| `training.progress` | `/user/queue/player`, `/topic/admin.{sessionId}` | `training` | job started, paused, resumed, and after every 5 finished episodes, at most once per 250 ms per job (`window` then spans all episodes since the job's previous event) |
| `training.finished` | `/user/queue/player`, `/topic/admin.{sessionId}` | `training` | job COMPLETED, FAILED or CANCELLED |
| `attempt.step` | `/user/queue/player`, `/topic/admin.{sessionId}` | `attempts` | every recorded tick of a scored run |
| `attempt.finished` | `/user/queue/player`, `/topic/admin.{sessionId}` | `attempts` | a scored run is settled (SUCCESS, FAILURE, ABORTED) |
| `leaderboard.updated` | `/topic/screen.{sessionId}`, `/topic/admin.{sessionId}` | `scores` | a participant joined, a best score changed, the stage changed, the final table was frozen |
| `presentation.updated` | `/topic/screen.{sessionId}` | `sessions` | the teacher showed a slide of the lesson presentation on the projector, changed it or took the presentation off |

Exactly one `session.*` event is published for every increment of the session version; its
`sessionVersion` equals `data.session.version`.
`presentation.updated` does not increment the session version; its envelope carries the unchanged `sessionVersion`.

`data` shapes:

```ts
// ---- session.* -------------------------------------------------------------------------------

/** session.updated */
interface SessionUpdatedData {
  session: SessionSnapshot;
  change: 'STARTED' | 'STAGE_UNLOCKED';
}

/** session.paused - the teacher's message is `session.pauseMessage`. */
interface SessionPausedData {
  session: SessionSnapshot;
}

/** session.resumed */
interface SessionResumedData {
  session: SessionSnapshot;
}

/** session.finished - the final table itself is read by REST (or arrives as leaderboard.updated). */
interface SessionFinishedData {
  session: SessionSnapshot;
  outcome: 'FINISHED' | 'CANCELLED';
}

// ---- participant.status ----------------------------------------------------------------------

interface ParticipantStatusData {
  participant: ParticipantDto;
  /** The participant's current stage, 0..6. */
  stage: number;
  stages: StageProgressDto[];
  change: 'JOINED' | 'RECOVERED' | 'READY' | 'NOT_READY' | 'WAITING' | 'ONLINE' | 'OFFLINE';
}

// ---- model.updated ---------------------------------------------------------------------------

/** Never carries weights or biases: the client reads them with GET /player/model. */
interface ModelUpdatedData {
  participantId: string;
  /** Participant state version after the change. */
  stateVersion: number;
  modelId: string;
  revision: number;
  parentModelId: string | null;
  origin: ModelOrigin;
  stageNo: number;
  hiddenLayerSizes: number[];
  observationKeys: string[];
}

// ---- training.* ------------------------------------------------------------------------------

interface TrainingProgressData {
  participantId: string;
  jobId: string;
  status: TrainingJobStatus; // QUEUED | RUNNING | PAUSED here
  requestedEpisodes: number;
  /** Cumulative; never decreases for a job. */
  completedEpisodes: number;
  /** Exploration rate used for the last finished episode, 0..1; null before the first one. */
  epsilon: number | null;
  /** The episodes finished since the previous progress event; null when none (status change only). */
  window: {
    fromEpisode: number;
    toEpisode: number;
    meanReward: number;
    successRate: number; // 0..1
    meanSteps: number;
  } | null;
  /** Aggregate over all episodes done so far. */
  summary: TrainingSummaryDto;
}

interface TrainingFinishedData {
  participantId: string;
  /** Participant state version after the job was finalised. */
  stateVersion: number;
  /** Final job (status COMPLETED, FAILED or CANCELLED) without `episodes`. */
  job: TrainingJobDto;
  /** Currency returned for a failed job, 0 otherwise. */
  refundedAmount: number;
  walletBalance: number;
}

// ---- attempt.* -------------------------------------------------------------------------------

interface AttemptStepData {
  participantId: string;
  attemptId: string;
  stageNo: number;
  attemptNo: number;
  step: AttemptStepDto;
}

interface AttemptFinishedData {
  participantId: string;
  /** Participant state version after the attempt was settled. */
  stateVersion: number;
  attempt: AttemptDto;
  /** True when this attempt became the participant's best of its stage. */
  newBest: boolean;
  /** Currency granted for this attempt (equals `attempt.coinsEarned`). */
  coinsEarned: number;
  walletBalance: number;
  stages: StageProgressDto[];
  /** The participant's own scores after the attempt; `finalStanding` is null here. */
  scores: PlayerScoresDto;
}

// ---- leaderboard.updated ---------------------------------------------------------------------

type LeaderboardUpdatedData = LeaderboardView;

// ---- presentation.updated --------------------------------------------------------------------

/** presentation.updated - the whole presentation after the command. */
type PresentationUpdatedData = PresentationDto;

// ---- union -----------------------------------------------------------------------------------

type NeuroRobotEvent =
  | EventEnvelope<'session.updated', SessionUpdatedData>
  | EventEnvelope<'session.paused', SessionPausedData>
  | EventEnvelope<'session.resumed', SessionResumedData>
  | EventEnvelope<'session.finished', SessionFinishedData>
  | EventEnvelope<'participant.status', ParticipantStatusData>
  | EventEnvelope<'model.updated', ModelUpdatedData>
  | EventEnvelope<'training.progress', TrainingProgressData>
  | EventEnvelope<'training.finished', TrainingFinishedData>
  | EventEnvelope<'attempt.step', AttemptStepData>
  | EventEnvelope<'attempt.finished', AttemptFinishedData>
  | EventEnvelope<'leaderboard.updated', LeaderboardUpdatedData>
  | EventEnvelope<'presentation.updated', PresentationUpdatedData>;
```

Notes on single events:

- `model.updated` and `training.finished` of one finished training job come from one transaction:
  both carry the same `stateVersion`, `model.updated` is published first.
- `training.progress` and `attempt.step` do not change the participant state version.
  `TrainingJobDto.status` inside a snapshot may therefore lag behind the last `training.progress`
  by RUNNING or PAUSED; the events win until the next snapshot.
- `attempt.step` is produced at the server pace of the level (`tickIntervalMs`), not faster.
  With 20 participants running at once the admin topic carries at most about 70 small messages per
  second.
- `leaderboard.updated` is coalesced: at most one publication per session every 500 ms, always
  with the latest table. `LeaderboardView.version` grows by exactly one per publication.
- A pause freezes scored runs and training: no `attempt.step` and no episode progress is published
  while `session.paused` is in force. A job reports the freeze with one `training.progress`
  (`status: PAUSED`, `window: null`).

## 5. Ordering and the gap rule

Guarantees of the server:

1. An event is published only after the database transaction that caused it has committed.
2. Per destination, events are delivered in publication order.
3. Changes of one session are serialised by a row lock on `game_sessions`; changes of one
   participant by a row lock on `participant_state`. Versions therefore grow by exactly one per
   committed change, and events of one aggregate are published in version order.
4. Nothing is replayed. A client that was disconnected gets the present state from REST.

The participant state version (`PlayerSnapshot.version`, `stateVersion` in events and in REST
command responses) covers: participant status, current stage, stage progress and attempts used,
current model, wallet balance, the running attempt id and the unfinished training job id.

Client rules (implemented once, in the frontend hook `useSnapshotSync` of `feature/05-ui-kit`):

| Counter | Carried by | Rule |
|---|---|---|
| session version | `sessionVersion` of every envelope; `SessionSnapshot.version`; `HeartbeatResponse.sessionVersion` | let `known` be the last applied value. `v < known`: ignore a `session.*` event, apply other events normally. `v == known` or `v == known + 1`: apply. `v > known + 1`: gap, refetch |
| participant state version | `data.stateVersion` of `model.updated`, `training.finished`, `attempt.finished`; `stateVersion` of REST command responses; `HeartbeatResponse.stateVersion` | `v < known`: ignore. `v == known` or `v == known + 1`: apply and set `known = v`. `v > known + 1`: gap, refetch |
| step number | `data.step.stepNo` of `attempt.step`, per `attemptId` | `stepNo <= last`: ignore. `stepNo == last + 1`: apply. Larger: refetch `GET /player/attempts/{id}/replay` |
| episode counter | `data.completedEpisodes` of `training.progress`, per `jobId` | smaller than the last seen: ignore; otherwise apply (each event is cumulative, no gap handling needed) |
| leaderboard version | `LeaderboardView.version` | `v <= known`: ignore. `v == known + 1`: apply. Larger: apply it (the table is complete in itself) |
| presentation version | `PresentationDto.version` (event data, `ScreenSessionResponse.presentation`) | `v <= known`: ignore. Larger: apply it (the state is complete in itself) |

"Refetch" means: player `GET /player/me/snapshot`; admin `GET /admin/sessions/{id}/dashboard`;
screen `GET /screen/{id}/session` and `GET /screen/{id}/leaderboard`. The fetched state replaces the
local one and resets every counter.

Additional rules:

- Every handler is an idempotent replacement keyed by id (set the session, upsert the participant
  row, replace the attempt); an event applied twice gives the same state. Duplicates are dropped by
  `id` anyway.
- A player client refetches its snapshot after every `session.*` event: a session command changes
  each participant's own state (stage progress, aborted attempt, status) without a separate
  per-player event.
- Connect and reconnect: (1) open the socket and subscribe, (2) buffer incoming events, (3) fetch
  the REST state, (4) apply the buffered events by the rules above, (5) go live. The socket never
  replaces the snapshot after a reconnect.
- While the socket is down a player client keeps sending `POST /player/heartbeat` every 15 s and
  compares the returned versions with its own; a difference is a gap.

## 6. What never travels over the socket

- Weights, biases or any other part of `ModelParameters`, of anyone. Models are read by REST only
  (`GET /player/model` for the owner, the inspector routes for the teacher).
- Anything about another participant on a player's destinations. `/topic/session.{id}` carries
  only the session state; a player cannot subscribe to the admin or the screen topic.
- Secrets: session tokens, the screen token, recovery codes, CSRF tokens, password material,
  token hashes.
- Client addresses, user agents and any device identifier.
- Hidden parts of the world manifest: seeds of the session, reward tables and training
  hyperparameters.
- Wallet balances, attempts and Q-values of participants on `/topic/screen.{id}`: the screen
  receives `LeaderboardView` only, which holds aliases, robot names, avatars and scores.
