# NeuroRobot architecture (frozen contract)

Frozen together with `docs/contracts/openapi.yaml`, `docs/contracts/events.md`,
`docs/contracts/robotics-world-v1.md` and
`backend/src/main/resources/db/migration/V1__init.sql`, `V2__session_presentation.sql` and `V3__levels.sql`. Later streams build against these seven
files; a change to any of them is a change request to the abstract planner, not a local edit.

Stack: Java 25, Spring Boot 4.1, Maven, PostgreSQL 18, Flyway, one modular monolith
(`ua.nure.neurorobot`); React + TypeScript + Vite + SCSS, one SPA with the entry routes `/player`,
`/admin`, `/screen`; STOMP over WebSocket for announcements, stateless REST for commands and
snapshots. Sources: master specification v1.0 (sections 6 to 22, appendices A and B) and
`NEUROROBOT-parallel-agents-plan.md` (sections 1.2, 3, 5, 6).

Contents: (a) backend module map, (b) layer rule and cross-cutting rules, (c) Java ports,
(d) state machines, (e) invariants, (f) frontend map, (g) decisions taken where the specification
was open.

---

## (a) Backend module map

Root package `ua.nure.neurorobot`. One module is one sub-package. "Owner" is the feature branch of
plan section 6 that writes the module's production code; S1 is the skeleton on `develop`.

| Module | Responsibility | Owner | REST tag |
|---|---|---|---|
| `infra` | Configuration, `Clock` bean, problem-details error handling (`ApiException`, `ProblemCode`), rate limiter, request size limits, OpenAPI (springdoc) setup, health and readiness, scheduled purge of expired sessions | S1 | none (actuator) |
| `events` | The catalogue of application events (`events.api`, section c.6) and the append-only journal `game_events` (`EventService`: append, query, aggregate). One listener stores every `DomainEvent` | S1 | none |
| `worlds` | World SDK (`worlds.sdk`, plain Java), the pilot world (`worlds.robotics`, plain Java), `WorldRegistry` (installs adapters found on the class path into `world_modules` at startup), `WorldConfigService` (level, upgrades, scoring, public world view) | `feature/03-game-core-robotics` | Worlds |
| `ai` | Plain Java: model value types, `DenseNetwork` inference and trace, `ModelFactory` (seeded initialisation, input extension), `ModelValidator`, `DqnTrainer` behind `LearningAlgorithm`, seeded random generator | `feature/02-ai-core` | none |
| `simulation` | Plain Java: `SimulationRunner`, the deterministic tick function of a scored run (world + frozen model in, step out) | `feature/10-attempts` | none |
| `auth` | Opaque tokens and their hashes, the three cookies, security filter chain, CSRF, principals, login rate limit; admin accounts and admin sessions; participant credentials and recovery code; screen access | `feature/01-admin-auth` (classes of other owners: table a.3) | Auth |
| `realtime` | STOMP endpoint `/ws`, handshake authentication, subscription rules, envelope, `RealtimePublisher` (publication after commit), presence signals | `feature/04-realtime` | none |
| `sessions` | `game_sessions`, `session_control_events`; teacher commands; `SessionStateMachine`, `SessionClock`; join code, screen token, session expiry | `feature/06-sessions` | Sessions |
| `participants` | `participants`, `participant_state`, `stage_progress`, `command_receipts`; lookup by code, join, recover, ready, heartbeat, stage complete; the player command pipeline (`PlayerCommandExecutor`) and the state head (`ParticipantStateService`) | `feature/07-participants` | Participants |
| `models` | `model_versions`; initial model, architecture change, weight patch, rollback, diff, decision trace; inspector read routes for models | `feature/08-models` | Models |
| `wallet` | `wallet_transactions`, `purchases`; grants and spends, shop catalogue, sensor upgrades, training-pack sales, attempt rewards (earning rules of the manifest) | `feature/09-wallet-upgrades` | Wallet |
| `scores` | `best_stage_scores`; best attempt per stage, three leaderboard tables, final freeze, `LeaderboardPublisher` | `feature/12-scores` | Scores |
| `training` | `training_jobs`, `training_episode_summaries`; bounded worker pool, queue, checkpoints, pause and resume, finalisation into a TRAINED model, refunds | `feature/11-training` | Training |
| `attempts` | `attempts`, `attempt_steps`; start, server-paced ticking (`AttemptTicker`), freeze and restore, settlement, abort on stage change, replay; inspector read routes for attempts | `feature/10-attempts` | Attempts |
| `sync` | Read-only assemblers of authoritative snapshots: `PlayerSnapshot`, `AdminDashboard`, `ScreenSessionResponse` | `feature/07-participants` (player), `feature/06-sessions` (admin, screen) | Sync |

Every route of `openapi.yaml` is implemented by the module named in its tag.

### a.1 Allowed dependencies

A module may use only the modules in its row. "Use" means: import the other module's `service`
port interfaces, its `dto` records and enums, and nothing else (never its `controller`,
`repository` or `model` package). From `auth` the game modules use only the principal types, which
their controllers read; from `events` only the catalogue `events.api`. The table is ordered; every row depends only on rows above it,
so there is no cycle. An ArchUnit test in S1 enforces the table.

| # | Module | May depend on |
|---|---|---|
| 1 | `infra` | (nothing) |
| 2 | `events` | `infra` |
| 3 | `worlds` | `infra`; the sub-packages `worlds.sdk` and `worlds.robotics` depend on nothing but the JDK |
| 4 | `ai` | `worlds.sdk` only; no Spring, no database, no Jackson |
| 5 | `simulation` | `worlds.sdk`, `ai`; no Spring, no database |
| 6 | `auth` | `infra`, `events` |
| 7 | `realtime` | `infra`, `events`, `auth` |
| 8 | `sessions` | `infra`, `events`, `auth`, `realtime`, `worlds` |
| 9 | `participants` | `infra`, `events`, `auth`, `realtime`, `worlds`, `sessions` |
| 10 | `models` | `infra`, `events`, `auth`, `realtime`, `worlds`, `ai`, `sessions`, `participants` |
| 11 | `wallet` | `infra`, `events`, `auth`, `realtime`, `worlds`, `sessions`, `participants`, `models` |
| 12 | `scores` | `infra`, `events`, `auth`, `realtime`, `sessions`, `participants` |
| 13 | `training` | `infra`, `events`, `auth`, `realtime`, `worlds`, `ai`, `sessions`, `participants`, `models`, `wallet` |
| 14 | `attempts` | `infra`, `events`, `auth`, `realtime`, `worlds`, `ai`, `simulation`, `sessions`, `participants`, `models`, `wallet`, `scores` |
| 15 | `sync` | `infra`, `worlds`, `auth`, `sessions`, `participants`, `models`, `wallet`, `scores`, `training`, `attempts` |

How the upward calls that a naive design would need are avoided:

- A lower module that must react to a higher one listens to an application event (section c.6):
  `participants`, `models`, `wallet`, `scores`, `training`, `attempts` react to session events;
  `models`, `wallet` and `scores` react to `ParticipantJoined`.
- A lower module that needs data owned by a higher one declares a small SPI that the higher module
  implements: `auth.service.SessionAccessResolver` (implemented by `sessions`),
  `realtime.service.SessionVersionSource` (implemented by `sessions`).
- Every module publishes its own realtime messages through `realtime.service.RealtimePublisher`;
  `realtime` knows no DTO of another module.

### a.2 Ports before features: the stub rule

S1 creates, for every port of section (c), the interface in the owning module and one stub bean
(`Stub<PortName>`, in the same `service` package) that returns the empty value of the port
(`Optional.empty()`, empty list, or throws `UnsupportedOperationException` for commands). The
owning feature deletes the stub in the commit that adds the real bean. This lets features of one
wave compile and start the application context without each other, and keeps file ownership
disjoint: a stub lives in the package of the module that will replace it.

### a.3 Classes of `auth` and `sync` by owner

| Class or group | Package | Owner |
|---|---|---|
| `SecurityConfig` (filter chain, stateless, CSRF double-submit), `TokenService` (32 random bytes, base64url, SHA-256 hex), `CookieFactory`, `RoleTokenAuthenticator` SPI and the cookie authentication filter, principals, `CsrfController`, `LoginRateLimiter` | `auth` | `feature/01-admin-auth` |
| `AdminAuthController`, `AdminAuthService`, `AdminAccount`, `AdminAuthSession`, their repositories, bootstrap of the single admin from configuration | `auth` | `feature/01-admin-auth` |
| `ParticipantAuthService` implementation, `ParticipantCredential`, its repository, participant `RoleTokenAuthenticator` | `auth` | `feature/07-participants` |
| `ScreenAccessController`, screen `RoleTokenAuthenticator` (uses `SessionAccessResolver`) | `auth` | `feature/06-sessions` |
| `PlayerSnapshotController`, `PlayerSnapshotService` | `sync` | `feature/07-participants` |
| `AdminDashboardController`, `AdminDashboardService`, `ScreenSessionController`, `ScreenSessionService` | `sync` | `feature/06-sessions` |

### a.4 DTO ownership

Schemas of `openapi.yaml` become Java records (enums for enum schemas) with the same name in the
`dto` package of the owning module; TypeScript types keep the same names.

| Module | Schemas |
|---|---|
| `infra` (`infra.error`) | `ProblemDetail`, `FieldErrorDto`, `ProblemCode` |
| `auth` | `CsrfTokenResponse`, `AdminLoginRequest`, `AdminMeResponse`, `ScreenAccessRequest`, `ScreenAccessResponse` |
| `worlds` | `WorldListResponse`, `WorldSummaryDto`, `WorldLevelSummaryDto`, `WorldViewDto`, `ObservationKeyDto`, `ActionKeyDto`, `WorldLevelViewDto`, `ArchitectureOptionDto`, `ScoringPolicyDto`, `StrategyViewDto`, `CtaDto`; the enums `WorldType`, `TrainingStrategy`, `UpgradeKind` are the SDK enums (`worlds.sdk`) |
| `ai` (value types reused as JSON shapes) | `LayerSpec`, `LayerKind`, `Activation`, `ModelArchitecture`, `ParameterTensor`, `ModelParameters` |
| `sessions` | `SessionSnapshot`, `SessionStatus`, `StageStatus`, `SessionCode` (string), `CreateSessionRequest`, `CreateSessionResponse`, `SessionCommandRequest`, `PauseSessionRequest`, `UnlockStageRequest`, `ScreenTokenResponse`, `AdminSessionListResponse`, `AdminSessionSummaryDto`, `PresentationDto`, `PresentationCommandRequest` |
| `participants` | `AvatarDto`, `AvatarOptionsDto`, `SessionLookupResponse`, `JoinRequest`, `JoinResponse`, `RecoverRequest`, `RecoverResponse`, `ParticipantDto`, `ParticipantStatus`, `StageProgressDto`, `ReadyRequest`, `StageCompleteRequest`, `ParticipantCommandResponse`, `HeartbeatResponse` |
| `models` | `ModelDto`, `ModelOrigin`, `ModelVersionSummaryDto`, `ModelHistoryResponse`, `ArchitectureRequest`, `WeightChangeDto`, `BiasChangeDto`, `WeightsPatchRequest`, `RollbackRequest`, `ModelCommandResponse`, `ModelDiffResponse`, `WeightDiffDto`, `BiasDiffDto`, `ActionScoreDto`, `DecisionTraceResponse`, `TraceSourceDto`, `TraceLayerDto`, `TraceNeuronDto`, `TraceEdgeDto` |
| `wallet` | `ShopCatalogueResponse`, `ShopItemDto`, `PurchaseRequest`, `PurchaseDto`, `PurchaseResponse`, `WalletTransactionDto`, `WalletHistoryResponse`, `WalletReason`, `WalletSourceType` |
| `scores` | `LeaderboardView`, `LeaderboardRowDto`, `NominationRowDto`, `StageScoreDto`, `PlayerScoresDto`, `FinalStandingDto` |
| `training` | `TrainRequest`, `TrainResponse`, `TrainingJobDto`, `TrainingJobStatus`, `TrainingSummaryDto`, `TrainingEpisodeDto` |
| `attempts` | `StartAttemptRequest`, `StartAttemptResponse`, `EnvironmentStateDto`, `AttemptDto`, `AttemptStatus`, `AttemptEndReason`, `AttemptListResponse`, `AttemptStepDto`, `AttemptReplay`, `ActiveAttemptDto` |
| `sync` | `PlayerSnapshot`, `PlayerPermissionsDto`, `PermissionDto`, `AdminDashboard`, `SessionTimerDto`, `DashboardParticipantDto`, `DashboardAnalyticsDto`, `StrategyCountsDto`, `ScreenSessionResponse` |

`StateVersion`, `Score`, `Seed` and `RecoveryCode` are not classes: `long`, `BigDecimal` (scale 3),
`long` and `String`. Realtime `data` shapes of `events.md` are records named as there
(`SessionUpdatedData`, ...) in the `dto` package of the publishing module.

---

## (b) Layer rule inside a module, and rules every module follows

### b.1 Layers

```
<module>/
  controller/   @RestController classes. HTTP only: bind and validate a request DTO (@Valid), read the
                principal, call ONE service method, return a response DTO. No business rule, no
                repository, no entity, no transaction.
  service/      Port interfaces (the module's public API for other modules) and their implementations.
                All business rules and all @Transactional boundaries. Maps entities to DTOs.
  repository/   Spring Data JPA interfaces and custom queries. Bound parameters only; never string
                concatenation. Used only by the same module's service layer.
  model/        JPA entities and their embeddables. Never leave the service layer, never appear in a
                controller signature or in another module.
  dto/          Java records (and enums) of openapi.yaml and events.md. The only types a controller
                accepts or returns, and the only data types other modules may import.
```

Direction of calls: `controller -> service -> repository -> model`; `dto` is used by controller and
service. A controller never calls a repository; a service never returns an entity.
`ai`, `simulation`, `worlds.sdk` and `worlds.robotics` have no layers: they are plain Java
packages with value types, interfaces and implementations.

Mapping rules that keep `ddl-auto=validate` green against `V1__init.sql`: `uuid -> UUID`,
`integer -> Integer/int`, `bigint -> Long/long`, `numeric(6,3)` and `numeric(12,4) -> BigDecimal`,
`timestamptz -> Instant`, `varchar/text -> String`, `jsonb -> @JdbcTypeCode(SqlTypes.JSON)` on a
record or `JsonNode`, `boolean -> boolean`. Enums are stored as their names (`@Enumerated(STRING)`).

### b.2 Authentication and authorisation

- `SessionCreationPolicy.STATELESS`; no `HttpSession`. One filter resolves the cookie of each role
  through the `RoleTokenAuthenticator` beans and sets an `AdminPrincipal`, `ParticipantPrincipal`
  or `ScreenPrincipal`.
- Path rules: `/api/v1/admin/**` needs `AdminPrincipal` (except `POST /admin/login`);
  `/api/v1/player/**` needs `ParticipantPrincipal`; `/api/v1/screen/{id}/**` needs a
  `ScreenPrincipal` of that session or the `AdminPrincipal` that owns it (except
  `POST /screen/{id}/access`); `/api/v1/csrf`, `/api/v1/join`, `/api/v1/recover`,
  `/api/v1/sessions/by-code/*` are public.
- A participant never passes an id of itself: `participantId` and `sessionId` always come from the
  principal. An admin route with `{sessionId}` first calls `SessionQuery.requireOwnedBy`; one with
  `{participantId}` then calls `ParticipantDirectory.requireInSession`.
- CSRF: `CookieCsrfTokenRepository` (cookie `XSRF-TOKEN`, header `X-XSRF-TOKEN`), required on every
  non-GET request including login, join and recover.
- Tokens: 32 random bytes from `SecureRandom`, base64url; the database stores
  `hex(SHA-256(token))`. The recovery code is 8 characters of the join-code alphabet shown as
  `XXXX-XXXX`; the database stores `hex(HMAC-SHA256(pepper, sessionId + ":" + code))`, the pepper
  comes from configuration. Tokens, codes and hashes are never logged.

### b.3 The command pipeline

Player commands (every `POST`, `PUT`, `PATCH` under `/player` except heartbeat) run through
`participants.service.PlayerCommandExecutor`, in one transaction:

1. lock the session row `FOR SHARE`, then the `participant_state` row `FOR UPDATE` (always in this
   order; session commands lock the session row `FOR UPDATE` and then participant rows, so the
   order is the same and there is no deadlock);
2. receipt lookup in `command_receipts`: same `commandId` and same `request_hash` returns the
   stored body and status with `Idempotent-Replay: true`; same id with another hash is
   `409 COMMAND_ID_REUSED`;
3. `expectedStateVersion` must equal `participant_state.state_version`, otherwise
   `409 STATE_VERSION_CONFLICT`;
4. the handler of the owning module runs: guard of `SessionStateMachine`, rules, changes;
5. `state_version` grows by exactly one for the whole command, whatever the handler and its
   listeners changed; the response DTO carries that value as `stateVersion`;
6. the receipt is stored; realtime messages registered through `RealtimePublisher` go out after
   the commit.

Server-initiated changes of a participant (a settled attempt, a finalised training job, the
listeners of session events) use `ParticipantStateService.mutate`: the same lock, one increment,
no receipt.

Admin session commands: lock the session row `FOR UPDATE`; replay through
`session_control_events (session_id, command_id)` (the stored `result_payload` is the
`SessionSnapshot`); compare `expectedStateVersion` with `game_sessions.state_version`;
`SessionStateMachine.transition`; version plus one; one control event row; in-transaction
listeners; one `session.*` realtime message after the commit. `createSession` is replayed through
`game_sessions (admin_id, create_command_id)` and `joinSession` through
`participants (session_id, join_command_id)`.

Presentation command (`setPresentation`): lock the session row `FOR UPDATE`; owner check; replay when
`commandId` equals `presentation_command_id` (same `slideIndex` and `expectedStateVersion = presentation_version - 1`: the stored
state with `Idempotent-Replay: true`; else `409 COMMAND_ID_REUSED`); compare `expectedStateVersion` with `presentation_version`;
refuse a FINISHED or CANCELLED session (`409 SESSION_FINISHED`); set `presentation_slide`, version plus one, keep the command id;
one `presentation.updated` to `/topic/screen.{sessionId}` after the commit. No change of `state_version`, no control row, no
`session.*` event, no `DomainEvent`. The lecturer's remote reads it with `getPresentation`
(`GET /admin/sessions/{sessionId}/presentation`, the same owner check, read-only), not through `/screen/**`.

### b.4 Application events and transactions

- Publisher: `ApplicationEventPublisher.publishEvent(record)` inside the transaction.
- A listener that changes data is a synchronous `@EventListener` with an explicit `@Order`
  (values in section c.6) and runs in the publisher's transaction: either everything commits or
  nothing.
- A listener that only signals something in memory (pause a worker, stop a ticker) is a
  `@TransactionalEventListener(phase = AFTER_COMMIT)`.
- The journal listener of `events` is synchronous with the lowest precedence and only inserts.

### b.5 Background work

- Scored runs: `attempts.AttemptTicker` schedules one tick per `tickIntervalMs` per running
  attempt on a `ScheduledExecutorService`; each tick is one short transaction (insert the step,
  update the attempt, on the last tick settle). After a restart the ticker resumes every `RUNNING`
  attempt from `attempts.current_state`. Settlement is ONE `UPDATE` of the attempt row: the
  database rejects any later change (`trg_attempts_frozen_inputs`).
- Training: a fixed pool (`neurorobot.training.workers`, default 2 threads) takes `QUEUED` jobs in
  `created_at` order. The worker checks a stop flag after every episode; pause, stage change and
  finish set it. A checkpoint is stored every 10 episodes and at every stop. After a restart,
  `RUNNING` and `PAUSED` jobs continue from their checkpoint.
- While a session is paused neither a tick nor an episode is executed for it.

### b.6 Errors

Services throw `ApiException(ProblemCode, detail)`; one `@RestControllerAdvice` in `infra` turns it,
Bean Validation errors and unknown exceptions into `application/problem+json`. A unique-constraint
violation of an idempotency key is caught by the owning service and answered as a replay, never as
a 500.

| HTTP | `ProblemCode` values |
|---|---|
| 400 | `VALIDATION_FAILED`, `MALFORMED_REQUEST` |
| 401 | `UNAUTHENTICATED`, `INVALID_CREDENTIALS`, `RECOVERY_FAILED`, `SCREEN_TOKEN_INVALID` |
| 403 | `FORBIDDEN`, `CSRF_INVALID` |
| 404 | `SESSION_NOT_FOUND`, `PARTICIPANT_NOT_FOUND`, `MODEL_NOT_FOUND`, `ATTEMPT_NOT_FOUND`, `TRAINING_JOB_NOT_FOUND`, `WORLD_NOT_FOUND` |
| 409 | `STATE_VERSION_CONFLICT`, `COMMAND_ID_REUSED`, `ILLEGAL_TRANSITION`, `ACTIVE_SESSION_EXISTS`, `ALIAS_TAKEN`, `SESSION_NOT_JOINABLE`, `SESSION_NOT_IN_LOBBY`, `SESSION_NOT_ACTIVE`, `SESSION_PAUSED`, `SESSION_FINISHED`, `STAGE_NOT_OPEN`, `ATTEMPT_RUNNING`, `TRAINING_ACTIVE` |
| 422 | `ATTEMPT_LIMIT_REACHED`, `NO_MODEL`, `INSUFFICIENT_BALANCE`, `ARCHITECTURE_NOT_ALLOWED`, `WEIGHT_NOT_EDITABLE`, `WEIGHT_INDEX_OUT_OF_RANGE`, `MODEL_VERSION_LIMIT`, `ROLLBACK_TARGET_INVALID`, `OBSERVATION_SIZE_MISMATCH`, `OBSERVATION_OUT_OF_RANGE`, `PACK_NOT_AVAILABLE`, `PACK_LIMIT_REACHED`, `STRATEGY_NOT_ALLOWED`, `UPGRADE_NOT_AVAILABLE`, `UPGRADE_ALREADY_OWNED`, `ALIAS_REJECTED`, `SESSION_FULL`, `WORLD_NOT_ACTIVE` |
| 429 | `RATE_LIMITED` |
| 500 | `INTERNAL_ERROR` |

Rate limits (in-memory token buckets in `infra`, values in configuration): login 5 per minute per
address; join 40; recover 40; lookup by code 90 (a class of 30 behind one address); any authenticated principal 120 requests per
minute; player mutations 30 per minute per participant.

Platform limits (configuration `neurorobot.*`, not per world): 40 participants per session;
200 model versions per participant; session lifetime 4 hours from creation; lesson budget shown
to the teacher 30 minutes; presence timeout 45 seconds.

---

## (c) Java ports

The code blocks below are the frozen signatures. S1 copies them into the source tree unchanged
(one top-level type per file); features add implementations, not new parameters. Each block is one
package. They compile as written against the DTO records of section a.4.

### c.1 World SDK: `WorldAdapter`, `WorldManifest` and its parts

Plain Java, no Spring, no database, no JSON library. A world is trusted code compiled into the
application; nothing here executes participant-supplied code.

A manifest holds 2 to 5 levels (`ManifestValidator`), and every module reads the number of levels
of a session's world from its manifest (for example `WorldConfigService.worldSummary(worldKey,
worldVersion).levels().size()`), never from a literal. No record of this package changed for world
version 1.1.0 of `robotics`: the range of its goal sensors and its practice maps are adapter data
like its maps, covered by `environmentDigest` and shown through `scene`
(`robotics-world-v1.md` sections 3, 4, 9 and 16).

```java
package ua.nure.neurorobot.worlds.sdk;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** Kind of world; tells the client which renderer to use for `scene` and `EnvironmentState.data`. */
public enum WorldType { GRID_NAVIGATION, SOUND_LAB, OTHER }

/** The three training strategies of the specification (section 10.4). */
public enum TrainingStrategy { EXPLORER, CAUTIOUS, REWARD_SEEKER }

/** Why an environment is created. SCORED runs are fully deterministic and may end on a detected loop. */
public enum RunMode { TRAINING, SCORED }

/** Kind of shop item. */
public enum UpgradeKind { TRAINING_PACK, SENSOR }

/** How a step outcome is treated by scoring (mistake classes) and by strategies (reward multipliers). */
public enum OutcomeCategory { NEUTRAL, GOAL, COLLISION, DANGER, OTHER_MISTAKE, BONUS }

/**
 * One named input feature.
 *
 * @param key         stable identifier, lower snake case
 * @param title       short label for the UI
 * @param description what the sensor reports, one sentence
 * @param min         smallest value the feature can take (not below -1)
 * @param max         largest value the feature can take (not above 1)
 * @param base        true: part of every model; false: added by a SENSOR upgrade
 */
public record ObservationKey(String key, String title, String description, double min, double max, boolean base) {}

/** One named action, an output neuron of every model of the world. */
public record ActionKey(String key, String title, String description) {}

/**
 * A topology a player may ask for: which inputs the model reads and its hidden layers.
 *
 * @param observationKeys  ordered subset of the manifest's observation keys
 * @param hiddenLayerSizes neurons per hidden layer, empty for a direct input-to-output model
 */
public record ArchitectureSpec(List<String> observationKeys, List<Integer> hiddenLayerSizes) {}

/**
 * One level (stage) of a world.
 *
 * @param stageNo                 1-based stage number
 * @param name                    display name ("Architect", "Trainer")
 * @param maxAttempts             scored attempts allowed, at most 3
 * @param tickLimit               a run or training episode ends as failed after this many ticks
 * @param tickIntervalMs          server pace of a scored run
 * @param baseObservationKeys     inputs of a model before any SENSOR upgrade
 * @param allowedArchitectures    allowed hidden-layer lists; an empty inner list is the direct model
 * @param defaultArchitecture     hidden layers of the model created at join (stage 1) 
 * @param editableWeightSelectors selectors of parameters a player may patch by hand: {@code w:<layer>:<to>:<from>}
 *                                and {@code b:<layer>:<index>}, each part a number or {@code *}; empty: no manual edits
 * @param availableUpgradeKeys    shop items sold at this stage
 * @param allowedStrategies       strategies selectable at this stage
 * @param challengeSeed           seed of the scored variant of this level, 0 .. 2^53-1
 */
public record LevelDefinition(
        int stageNo,
        String name,
        int maxAttempts,
        int tickLimit,
        int tickIntervalMs,
        List<String> baseObservationKeys,
        List<List<Integer>> allowedArchitectures,
        List<Integer> defaultArchitecture,
        List<String> editableWeightSelectors,
        List<String> availableUpgradeKeys,
        List<TrainingStrategy> allowedStrategies,
        long challengeSeed) {}

/**
 * One thing that can happen in a step.
 *
 * @param key      outcome key reported by {@link StepResult#outcomes()}
 * @param category mistake class and strategy multiplier that apply
 * @param reward   training reward before strategy multipliers
 */
public record OutcomeRule(String key, OutcomeCategory category, double reward) {}

/**
 * Parameters of one training strategy. A strategy changes training only; scoring ignores it.
 *
 * @param strategy             which strategy
 * @param title                display name
 * @param description          what really changes, in plain words
 * @param epsilonStart         exploration rate of the first episode, 0..1
 * @param epsilonEnd           exploration rate after the decay, 0..epsilonStart
 * @param epsilonDecayFraction share of the job's episodes over which epsilon falls linearly, 0..1
 * @param collisionMultiplier  factor applied to rewards of category COLLISION
 * @param dangerMultiplier     factor applied to rewards of category DANGER
 * @param bonusMultiplier      factor applied to rewards of category BONUS
 */
public record StrategyProfile(
        TrainingStrategy strategy,
        String title,
        String description,
        double epsilonStart,
        double epsilonEnd,
        double epsilonDecayFraction,
        double collisionMultiplier,
        double dangerMultiplier,
        double bonusMultiplier) {

    /** Factor this strategy applies to a reward of the given category; 1 for every other category. */
    public double multiplier(OutcomeCategory category) {
        return switch (category) {
            case COLLISION -> collisionMultiplier;
            case DANGER -> dangerMultiplier;
            case BONUS -> bonusMultiplier;
            case NEUTRAL, GOAL, OTHER_MISTAKE -> 1.0;
        };
    }

    /** Exploration rate for a 0-based episode index of a job with {@code totalEpisodes} episodes. */
    public double epsilonAt(int episodeIndex, int totalEpisodes) {
        double decayEpisodes = Math.max(1.0, epsilonDecayFraction * totalEpisodes);
        double progress = Math.min(1.0, episodeIndex / decayEpisodes);
        return epsilonStart + (epsilonEnd - epsilonStart) * progress;
    }
}

/** The training reward table of a world. It never influences the rating. */
public record RewardPolicy(List<OutcomeRule> outcomes) {

    /** Category of an outcome key; NEUTRAL when the key is unknown. */
    public OutcomeCategory categoryOf(String outcomeKey) {
        for (OutcomeRule rule : outcomes) {
            if (rule.key().equals(outcomeKey)) {
                return rule.category();
            }
        }
        return OutcomeCategory.NEUTRAL;
    }

    /** Reward of one step under a strategy: sum of {@code rule.reward * profile.multiplier(rule.category)}. */
    public double reward(Collection<String> outcomeKeys, StrategyProfile profile) {
        double sum = 0.0;
        for (OutcomeRule rule : outcomes) {
            if (outcomeKeys.contains(rule.key())) {
                sum += rule.reward() * profile.multiplier(rule.category());
            }
        }
        return sum;
    }

    /** Reward of one step with every multiplier equal to 1 (used for the diagnostic reward of scored runs). */
    public double neutralReward(Collection<String> outcomeKeys) {
        double sum = 0.0;
        for (OutcomeRule rule : outcomes) {
            if (outcomeKeys.contains(rule.key())) {
                sum += rule.reward();
            }
        }
        return sum;
    }
}

/**
 * Coefficients of the public scoring formula (specification section 12.2).
 *
 * @param collisionPenalty quality points lost per collision
 * @param dangerPenalty    quality points lost per dangerous decision
 * @param otherPenalty     quality points lost per other mistake
 * @param qualityWeight    weight of quality in the combined score
 * @param speedWeight      weight of speed in the combined score; qualityWeight + speedWeight = 1
 */
public record ScoringPolicy(
        double collisionPenalty, double dangerPenalty, double otherPenalty, double qualityWeight, double speedWeight) {}

/**
 * Currency rules of a world. Currency never influences the rating.
 *
 * @param startBudget               granted once at join
 * @param attemptParticipationGrant granted once per stage for the first attempt settled as SUCCESS or FAILURE
 * @param firstSuccessGrant         granted once per stage for the first successful attempt
 * @param personalBestGrant         granted for each later attempt that beats the participant's best of the stage
 * @param bonusGrant                granted once per stage per bonus item collected in a scored attempt
 */
public record EconomyPolicy(
        int startBudget, int attemptParticipationGrant, int firstSuccessGrant, int personalBestGrant, int bonusGrant) {}

/**
 * One shop item.
 *
 * @param key                  stable identifier, for example {@code train.small}
 * @param kind                 TRAINING_PACK or SENSOR
 * @param title                display name
 * @param description          honest effect, no promise of improvement
 * @param price                currency, 0 for a free item
 * @param stages               stages at which the item is sold
 * @param episodes             TRAINING_PACK: episodes of the job; otherwise null
 * @param observationKey       SENSOR: the input it adds; otherwise null
 * @param maxPurchasesPerStage limit per participant and stage, null for no limit (a SENSOR is always once per participant)
 */
public record UpgradeDefinition(
        String key,
        UpgradeKind kind,
        String title,
        String description,
        int price,
        List<Integer> stages,
        Integer episodes,
        String observationKey,
        Integer maxPurchasesPerStage) {}

/**
 * Hyperparameters the learning algorithm starts from, per world.
 *
 * @param algorithmKey          key of the {@code LearningAlgorithm} to use, for example {@code dqn-simple}
 * @param learningRate          gradient step size
 * @param gamma                 discount factor, 0..1
 * @param replayCapacity        experience buffer size in transitions
 * @param batchSize             transitions per gradient step
 * @param targetSyncEvery       environment steps between copies of the online network to the target network
 * @param learnStartTransitions transitions collected before the first gradient step
 * @param huberDelta            threshold of the Huber loss
 * @param parameterClip         every weight and bias is clamped to [-parameterClip, parameterClip] after each update
 * @param initWeightRange       initial weights are uniform in [-initWeightRange, initWeightRange]; initial biases are 0
 * @param randomStartEvery      every n-th training episode starts from a random free pose, the others from the level start; 0: never
 */
public record TrainingDefaults(
        String algorithmKey,
        double learningRate,
        double gamma,
        int replayCapacity,
        int batchSize,
        int targetSyncEvery,
        int learnStartTransitions,
        double huberDelta,
        double parameterClip,
        double initWeightRange,
        int randomStartEvery) {}

/**
 * Resource limits of one training job.
 *
 * @param maxEpisodesPerJob       upper bound of a pack's episodes
 * @param timeLimitMs             wall-clock budget of a job, pauses excluded
 * @param progressEveryEpisodes   a progress message is published after this many episodes
 * @param checkpointEveryEpisodes a checkpoint is stored after this many episodes
 */
public record TrainingLimits(int maxEpisodesPerJob, long timeLimitMs, int progressEveryEpisodes, int checkpointEveryEpisodes) {}

/** The single call to action of the final screen; null in a manifest that has none. */
public record CtaConfig(String title, String text, String url) {}

/**
 * Versioned declaration of a world: everything that is a number or a text, nothing that is code.
 * Stored as JSON in {@code world_modules.manifest}; open product values live here, not in code.
 *
 * @param key              stable world identifier
 * @param version          immutable version, MAJOR.MINOR.PATCH
 * @param title            display name
 * @param description      educational goal
 * @param type             renderer family
 * @param observations     every observation key, base and purchasable, in the order worlds report them
 * @param actions          every action key, in output-neuron order
 * @param levels           level definitions, index 0 is stage 1
 * @param rewardPolicy     training rewards
 * @param scoringPolicy    scoring coefficients
 * @param strategies       one profile per training strategy
 * @param economy          currency rules
 * @param upgrades         shop catalogue
 * @param trainingDefaults hyperparameters
 * @param trainingLimits   resource limits of a job
 * @param weightStep       slider step of the weight editor
 * @param presenterNotes   teacher material: examples, moments for a pause
 * @param cta              call to action, may be null
 * @param assets           logical asset name to URL
 */
public record WorldManifest(
        String key,
        String version,
        String title,
        String description,
        WorldType type,
        List<ObservationKey> observations,
        List<ActionKey> actions,
        List<LevelDefinition> levels,
        RewardPolicy rewardPolicy,
        ScoringPolicy scoringPolicy,
        List<StrategyProfile> strategies,
        EconomyPolicy economy,
        List<UpgradeDefinition> upgrades,
        TrainingDefaults trainingDefaults,
        TrainingLimits trainingLimits,
        double weightStep,
        List<String> presenterNotes,
        CtaConfig cta,
        Map<String, String> assets) {}

/**
 * Immutable state of an environment. {@code data} holds only JSON-compatible values (String, Integer, Long,
 * Double, Boolean, List, Map) so that it can be stored in {@code attempts.current_state} and sent to clients.
 *
 * @param tick  ticks executed so far
 * @param ended true after the terminal step
 * @param data  world-specific content
 */
public record EnvironmentState(int tick, boolean ended, Map<String, Object> data) {}

/**
 * What the sensors report in a state.
 *
 * @param keys          all observation keys of the manifest, in manifest order
 * @param featureValues one value per key
 */
public record Observation(List<String> keys, double[] featureValues) {

    /** Values for the given keys, in the given order: the input vector of a model that reads {@code wantedKeys}. */
    public double[] select(List<String> wantedKeys) {
        double[] selected = new double[wantedKeys.size()];
        for (int i = 0; i < selected.length; i++) {
            selected[i] = featureValues[keys.indexOf(wantedKeys.get(i))];
        }
        return selected;
    }
}

/**
 * Result of one action.
 *
 * @param nextState    state after the action
 * @param outcomes     outcome keys that happened, each known to the manifest's reward policy
 * @param reward       neutral training reward of the step ({@link RewardPolicy#neutralReward})
 * @param mistakeDelta number of outcomes of category COLLISION, DANGER or OTHER_MISTAKE
 * @param success      true when the goal was reached by this step
 * @param done         true when the run ended by this step
 * @param endReason    null while running; otherwise GOAL, LOOP or TICK_LIMIT
 */
public record StepResult(
        EnvironmentState nextState,
        List<String> outcomes,
        double reward,
        int mistakeDelta,
        boolean success,
        boolean done,
        String endReason) {}

/** Facts of a finished scored run, the only input of scoring. */
public record ScoredRun(
        boolean success, int ticks, int collisions, int dangerousDecisions, int otherMistakes, long seed, int stage) {}

/**
 * Rating of one scored run, each value rounded half-up to 3 decimals.
 *
 * @param success        the goal was reached
 * @param quality        0..100, null when not successful
 * @param speed          0..100, null when not successful
 * @param combined       qualityWeight * quality + speedWeight * speed from the unrounded values; 0 when not successful
 * @param simulatedTicks ticks of the run
 * @param mistakes       collisions + dangerous decisions + other mistakes
 */
public record ScoreResult(
        boolean success, BigDecimal quality, BigDecimal speed, BigDecimal combined, int simulatedTicks, int mistakes) {}

/** Thrown by a world when a request breaks one of its rules. */
public class WorldRuleViolationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final String rule;

    /**
     * @param rule    short machine-readable rule name, for example {@code ARCHITECTURE_NOT_ALLOWED}
     * @param message human-readable explanation
     */
    public WorldRuleViolationException(String rule, String message) {
        super(message);
        this.rule = rule;
    }

    /** The broken rule. */
    public String rule() {
        return rule;
    }
}

/**
 * A thematic world. Implementations are stateless, thread-safe and deterministic: the same arguments always
 * give the same result, on every machine. No clock, no unseeded randomness, no I/O.
 */
public interface WorldAdapter {

    /** The declaration of this world and version. */
    WorldManifest manifest();

    /**
     * Start state of a run.
     *
     * @param seed  SCORED: the challenge seed of the level; TRAINING: a per-episode seed (it may choose the start pose)
     * @param stage 1-based stage number
     * @param mode  TRAINING or SCORED
     */
    EnvironmentState initialState(long seed, int stage, RunMode mode);

    /** Sensor values of a state, for every observation key of the manifest. */
    Observation observe(EnvironmentState state);

    /** Action keys that may be chosen in a state, in manifest order; never empty before the end. */
    List<String> availableActions(EnvironmentState state);

    /**
     * Applies one action. Pure: {@code state} is not modified.
     *
     * @throws IllegalArgumentException when the action is not available or the state has ended
     */
    StepResult step(EnvironmentState state, String actionKey);

    /** Seed of the scored variant for a session, stage and attempt number (1..3). Equal for all participants. */
    long createChallengeSeed(long sessionSeed, int stage, int attemptNo);

    /** Rating of a finished scored run by the manifest's scoring policy. */
    ScoreResult score(ScoredRun run);

    /**
     * Checks a requested topology against the level.
     *
     * @throws WorldRuleViolationException with rule {@code ARCHITECTURE_NOT_ALLOWED}
     */
    void validateArchitecture(ArchitectureSpec architecture, int stage);

    /** Fewest ticks in which the goal of the scored variant can be reached without any mistake. */
    int theoreticalMinTicks(long seed, int stage);

    /** JSON-compatible render data of the scored variant (map layout, start, goal); no hidden information. */
    Map<String, Object> scene(long seed, int stage);

    /** Hex SHA-256 over the canonical form of the variant and the rules version; stored with every attempt. */
    String environmentDigest(long seed, int stage);

    /** Stable ids of currency-bearing items collected so far in a run (bonus cells), for the wallet rules. */
    List<String> collectedRewardIds(EnvironmentState state);
}
```

### c.2 AI core: model value types, inference, `LearningAlgorithm`

Plain Java. Depends on `worlds.sdk` only. Every number that leaves this package is finite.

```java
package ua.nure.neurorobot.ai;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import ua.nure.neurorobot.worlds.sdk.StrategyProfile;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** Role of a layer. */
public enum LayerKind { INPUT, DENSE, OUTPUT }

/** Activation function of a layer. MVP models use TANH for DENSE and LINEAR for INPUT and OUTPUT. */
public enum Activation { LINEAR, TANH, RELU }

/** One layer of a dense network. */
public record LayerSpec(LayerKind kind, int units, Activation activation) {}

/**
 * Topology of a model. {@code layers[0]} is INPUT with one unit per observation key, the last is OUTPUT with one
 * unit per action key, anything between is DENSE. Any number of DENSE layers is supported by the engine.
 */
public record ModelArchitecture(
        int schemaVersion, List<String> observationKeys, List<String> actionKeys, List<LayerSpec> layers) {}

/** Weights between two neighbouring layers, row-major: {@code values[to * cols + from]}. */
public record ParameterTensor(int rows, int cols, double[] values) {}

/**
 * All parameters of a model. {@code weights.get(k)} connects layer k to layer k + 1; {@code biases.get(k)}
 * belongs to layer k + 1.
 */
public record ModelParameters(int schemaVersion, List<ParameterTensor> weights, List<double[]> biases) {}

/** One immutable model version as the engine sees it. */
public record ModelSnapshot(
        UUID id, int revision, UUID parentModelId, ModelArchitecture architecture, ModelParameters parameters, String sha256) {}

/** One edge of a forward pass: {@code contribution = weight * input}. */
public record TraceEdge(int layer, int from, int to, double weight, double input, double contribution) {}

/**
 * A complete forward pass for one input vector.
 *
 * @param weightedSums per layer, per neuron: sum of contributions plus bias (layer 0: the input value)
 * @param activations  per layer, per neuron: activation function applied to the weighted sum
 * @param edges        every edge with its contribution
 * @param qValues      output of the last layer, one value per action key
 * @param chosenAction index of the largest Q-value; ties go to the lowest index
 */
public record DecisionTrace(
        List<double[]> weightedSums, List<double[]> activations, List<TraceEdge> edges, double[] qValues, int chosenAction) {}

/** Inference of a dense network. The same code serves scored runs, training and "show the math". */
public interface ModelInference {

    /** Q(s, a) for every action, in action-key order. */
    double[] predictQ(ModelSnapshot model, double[] features);

    /**
     * Greedy choice among the available actions: the largest Q-value; ties go to the action that comes first in
     * {@code actionKeys}.
     *
     * @return index into {@code actionKeys}
     */
    int chooseAction(double[] qValues, List<String> actionKeys, List<String> availableActions);

    /** Forward pass with every intermediate number. */
    DecisionTrace trace(ModelSnapshot model, double[] features);
}

/** Creates and reshapes models deterministically. */
public interface ModelFactory {

    /** Topology from keys and hidden-layer sizes (TANH hidden layers, LINEAR output). */
    ModelArchitecture architecture(List<String> observationKeys, List<String> actionKeys, List<Integer> hiddenLayerSizes);

    /** Seeded initial parameters: weights uniform in [-range, range], biases 0. */
    ModelParameters initialise(ModelArchitecture architecture, long seed, double range);

    /**
     * Parameters for a topology that reads more inputs than before. Existing weights keep their values; the
     * weights of every new input are 0, so behaviour is unchanged until training or a manual edit.
     */
    ModelParameters extendInputs(ModelArchitecture from, ModelParameters parameters, ModelArchitecture to);
}

/** Guards against invalid models (specification: ModelValidator). */
public interface ModelValidator {

    /** @throws IllegalArgumentException when tensor shapes do not match the topology */
    void validateDimensions(ModelArchitecture architecture, ModelParameters parameters);

    /** @throws IllegalArgumentException when a value lies outside [-limit, limit] */
    void validateRanges(ModelParameters parameters, double limit);

    /** @throws IllegalArgumentException when a value is NaN or infinite */
    void validateFinite(ModelParameters parameters);

    /** Hex SHA-256 of the canonical byte form of the parameters (schema version, shapes, IEEE-754 bits, big-endian). */
    String computeHash(ModelParameters parameters);
}

/**
 * Everything one training job needs. Field names follow the specification's TrainingConfig.
 *
 * @param episodes              episodes to run
 * @param maxStepsPerEpisode    the level's tick limit
 * @param learningRate          gradient step size
 * @param gamma                 discount factor
 * @param epsilonStart          exploration rate of the first episode
 * @param epsilonEnd            exploration rate after the decay
 * @param epsilonDecayFraction  share of the episodes over which epsilon falls linearly
 * @param replayCapacity        experience buffer size
 * @param batchSize             transitions per gradient step
 * @param targetSyncEvery       steps between target-network copies
 * @param learnStartTransitions transitions collected before learning starts
 * @param huberDelta            Huber loss threshold
 * @param parameterClip         clamp of every parameter after an update
 * @param randomStartEvery      every n-th episode starts from a random pose; 0: never
 * @param checkpointEveryEpisodes a checkpoint is reported after this many episodes
 * @param timeLimitMs           wall-clock budget; the job ends with the episodes done when it is used up
 */
public record TrainingConfig(
        int episodes,
        int maxStepsPerEpisode,
        double learningRate,
        double gamma,
        double epsilonStart,
        double epsilonEnd,
        double epsilonDecayFraction,
        int replayCapacity,
        int batchSize,
        int targetSyncEvery,
        int learnStartTransitions,
        double huberDelta,
        double parameterClip,
        int randomStartEvery,
        int checkpointEveryEpisodes,
        long timeLimitMs) {}

/** Result of one training episode. */
public record EpisodeSummary(int episodeNo, double totalReward, int steps, boolean success, double epsilon) {}

/**
 * Resumable state of a training job. Stored as JSON in {@code training_jobs.checkpoint}.
 *
 * @param architecture      topology being trained
 * @param parameters        online-network parameters after {@code completedEpisodes}
 * @param trainerState      algorithm-specific JSON-compatible state (target network, replay buffer, step counter)
 * @param completedEpisodes episodes finished
 * @param prngState         serialised state of the seeded random generator
 */
public record TrainingCheckpoint(
        ModelArchitecture architecture,
        ModelParameters parameters,
        Map<String, Object> trainerState,
        int completedEpisodes,
        String prngState) {}

/** Callbacks of a running job; called on the training thread, must return quickly. */
public interface TrainingListener {

    /** After every finished episode. */
    void onEpisode(EpisodeSummary summary);

    /** Every {@code checkpointEveryEpisodes} episodes and when the job stops. */
    void onCheckpoint(TrainingCheckpoint checkpoint);
}

/**
 * A learning algorithm behind one interface, so that DQN can be replaced or joined by others. Real learning:
 * the returned parameters are produced by the algorithm from experience, never scripted.
 */
public interface LearningAlgorithm {

    /** Registry key, for example {@code dqn-simple}. */
    String key();

    /**
     * Trains synchronously on the calling thread and returns when all episodes are done, the time limit is
     * reached or {@code stopRequested} becomes true (checked after every episode). Deterministic: the same
     * arguments give the same checkpoint. Resuming from a checkpoint gives the same result as an uninterrupted run.
     *
     * @param world         environment
     * @param stage         stage whose level is trained on
     * @param model         starting model (ignored when {@code resumeFrom} is given)
     * @param strategy      exploration schedule and reward multipliers
     * @param config        hyperparameters and limits
     * @param seed          seed of all randomness of the job
     * @param resumeFrom    checkpoint to continue from, or null
     * @param listener      progress callbacks
     * @param stopRequested polled after every episode
     * @return the last checkpoint; its {@code completedEpisodes} may be smaller than {@code config.episodes()}
     * @throws ArithmeticException when a parameter becomes NaN or infinite (the job fails, nothing is stored)
     */
    TrainingCheckpoint train(
            WorldAdapter world,
            int stage,
            ModelSnapshot model,
            StrategyProfile strategy,
            TrainingConfig config,
            long seed,
            TrainingCheckpoint resumeFrom,
            TrainingListener listener,
            BooleanSupplier stopRequested);
}
```

### c.3 Simulation: the deterministic tick

Plain Java. Scheduling, persistence and pause handling are in `attempts` (`AttemptTicker`).

```java
package ua.nure.neurorobot.simulation;

import java.util.List;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.worlds.sdk.EnvironmentState;
import ua.nure.neurorobot.worlds.sdk.ScoredRun;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;

/** Progress of a scored run between ticks; everything needed to continue after a pause or a restart. */
public record SimulationState(
        EnvironmentState environment,
        int stepNo,
        int collisions,
        int dangerousDecisions,
        int otherMistakes,
        int bonusesCollected,
        double rewardSum) {}

/**
 * One executed tick.
 *
 * @param stepNo       1-based step number
 * @param observation  input vector of the model before the action (the model's observation keys)
 * @param action       chosen action key
 * @param qValues      Q-values in action-key order
 * @param reward       neutral reward of the step
 * @param outcomes     outcome keys of the step
 * @param mistakeDelta mistakes added by the step
 * @param after        progress after the step
 * @param done         the run ended with this step
 * @param success      the goal was reached with this step
 * @param endReason    null, GOAL, LOOP or TICK_LIMIT
 */
public record SimulationStep(
        int stepNo,
        double[] observation,
        String action,
        double[] qValues,
        double reward,
        List<String> outcomes,
        int mistakeDelta,
        SimulationState after,
        boolean done,
        boolean success,
        String endReason) {}

/** Runs a frozen model in a world, one tick at a time. Same model, seed and world: same steps, always. */
public interface SimulationRunner {

    /** State before the first tick of a scored run. */
    SimulationState start(WorldAdapter world, long seed, int stage);

    /** Observes, lets the model choose greedily, applies the action. Pure. */
    SimulationStep advance(WorldAdapter world, ModelSnapshot model, SimulationState state);

    /** The facts of a finished run, ready for {@link WorldAdapter#score}. */
    ScoredRun toScoredRun(SimulationState finalState, boolean success, long seed, int stage);
}
```

### c.4 Sessions: `SessionStateMachine` and `SessionClock`

```java
package ua.nure.neurorobot.sessions.service;

import java.time.Instant;
import java.util.Optional;
import ua.nure.neurorobot.sessions.dto.SessionStatus;
import ua.nure.neurorobot.sessions.dto.StageStatus;

/** Teacher commands that move the session state machine. */
public enum SessionCommand { START, PAUSE, RESUME, UNLOCK, FINISH, CANCEL }

/**
 * Why a guard refuses. Each value is also a {@code ProblemCode} with the same name
 * (409 for state conflicts, 422 for rule violations, see architecture section b.6).
 */
public enum DenialReason {
    SESSION_NOT_JOINABLE,
    SESSION_FULL,
    SESSION_NOT_ACTIVE,
    SESSION_PAUSED,
    SESSION_FINISHED,
    STAGE_NOT_OPEN,
    ATTEMPT_RUNNING,
    TRAINING_ACTIVE,
    ATTEMPT_LIMIT_REACHED,
    NO_MODEL,
    WEIGHT_NOT_EDITABLE
}

/**
 * The state the machine works on; a projection of {@code game_sessions}.
 *
 * @param status  LOBBY, ACTIVE, FINISHED or CANCELLED
 * @param stage   0 lobby; ACTIVE: the open level, 1 to 5; FINISHED: the last level run plus one, 2 to 6;
 *                CANCELLED: unchanged
 * @param paused  global pause; only possible while ACTIVE
 * @param version session version before the command
 */
public record SessionState(SessionStatus status, int stage, boolean paused, long version) {}

/**
 * What a guard needs to know about one participant; a projection of {@code participant_state} and
 * {@code stage_progress} for the participant's current stage, plus two facts of the level definition.
 *
 * @param stage                  the participant's current stage
 * @param stageStatus            status of that stage for the participant
 * @param attemptsUsed           scored attempts already started at that stage
 * @param maxAttempts            the level's limit
 * @param attemptRunning         a scored attempt is RUNNING
 * @param trainingActive         a training job is QUEUED, RUNNING or PAUSED
 * @param hasModel               a current model exists
 * @param weightsEditableAtStage the level has at least one editable weight selector
 */
public record ParticipantActivity(
        int stage,
        StageStatus stageStatus,
        int attemptsUsed,
        int maxAttempts,
        boolean attemptRunning,
        boolean trainingActive,
        boolean hasModel,
        boolean weightsEditableAtStage) {}

/** Answer of a guard. */
public record GuardResult(boolean allowed, DenialReason reason) {

    /** The action is allowed. */
    public static GuardResult allow() {
        return new GuardResult(true, null);
    }

    /** The action is refused for the given reason. */
    public static GuardResult deny(DenialReason reason) {
        return new GuardResult(false, reason);
    }
}

/** Thrown by {@link SessionStateMachine#assertTransition}; mapped to 409 ILLEGAL_TRANSITION. */
public class IllegalTransitionException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /**
     * @param state   current state
     * @param command the refused command
     */
    public IllegalTransitionException(SessionState state, SessionCommand command) {
        super("Command " + command + " is not allowed in " + state.status() + " stage " + state.stage()
                + (state.paused() ? " (paused)" : ""));
    }
}

/**
 * The single place that decides what is allowed in which session state (tables in architecture section d).
 * Pure: no database, no clock. Services call it under the row locks of the command pipeline.
 */
public interface SessionStateMachine {

    /** @throws IllegalTransitionException when the command is not allowed in the state */
    void assertTransition(SessionState current, SessionCommand command);

    /** State after the command, with {@code version + 1}. Calls {@link #assertTransition} first. */
    SessionState transition(SessionState current, SessionCommand command);

    /** May a new participant join: LOBBY or ACTIVE, and fewer than {@code maxParticipants} participants. */
    GuardResult canJoin(SessionState session, int participantCount, int maxParticipants);

    /** May the participant buy a shop item (a training pack or an upgrade). */
    GuardResult canBuy(SessionState session, ParticipantActivity participant);

    /** May the participant replace the hidden layers or roll back to an earlier version. */
    GuardResult canEditArchitecture(SessionState session, ParticipantActivity participant);

    /** May the participant patch weights by hand. */
    GuardResult canEditWeights(SessionState session, ParticipantActivity participant);

    /** May the participant start a scored attempt. */
    GuardResult canStartAttempt(SessionState session, ParticipantActivity participant);

    /** May the participant start a training job. */
    GuardResult canTrain(SessionState session, ParticipantActivity participant);
}

/**
 * Time facts of a session; a projection of {@code game_sessions}.
 *
 * @param startedAt      when stage 1 was started, null in LOBBY
 * @param endedAt        when the session was finished or cancelled, null before
 * @param paused         a pause is running
 * @param pauseStartedAt start of the running pause, null when not paused
 * @param pauseTotalMs   sum of all finished pauses
 */
public record SessionTiming(Instant startedAt, Instant endedAt, boolean paused, Instant pauseStartedAt, long pauseTotalMs) {}

/** Pause and time arithmetic of a session. The only component that reads the application clock for game time. */
public interface SessionClock {

    /** Current instant of the application clock. */
    Instant now();

    /** True when nothing of the game may progress: the session is paused, or it is not ACTIVE. */
    boolean isFrozen(SessionState state);

    /** True when simulations and training may execute their next tick or episode: ACTIVE and not paused. */
    boolean canAdvance(SessionState state);

    /** Wall-clock milliseconds since the start, pauses included; 0 before the start; fixed after the end. */
    long elapsedMs(SessionTiming timing);

    /** Milliseconds of play since the start: {@link #elapsedMs} minus finished pauses and the running pause. */
    long effectiveElapsedMs(SessionTiming timing);

    /** Deadline of the current stage. Always empty in V1: stages are closed by the teacher, not by a timer. */
    Optional<Instant> getStageDeadline(SessionState state, SessionTiming timing);
}
```

### c.5 Service ports between modules

Each block is the public API of one module for the modules allowed to depend on it. Unless a
method says otherwise it joins the caller's transaction.

```java
package ua.nure.neurorobot.auth.service;

import java.security.Principal;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

/** Role of an authenticated caller. */
public enum Role { ADMIN, PARTICIPANT, SCREEN }

/** Authenticated caller of a REST request or a STOMP connection. */
public sealed interface NrPrincipal extends Principal permits AdminPrincipal, ParticipantPrincipal, ScreenPrincipal {

    /** The caller's role. */
    Role role();
}

/** The teacher. Name: the admin id. */
public record AdminPrincipal(UUID adminId, String username) implements NrPrincipal {
    @Override public Role role() { return Role.ADMIN; }
    @Override public String getName() { return adminId.toString(); }
}

/** One participant of one session. Name: the participant id (also the STOMP user name). */
public record ParticipantPrincipal(UUID participantId, UUID sessionId) implements NrPrincipal {
    @Override public Role role() { return Role.PARTICIPANT; }
    @Override public String getName() { return participantId.toString(); }
}

/** The read-only projector of one session. Name: {@code screen:<sessionId>}. */
public record ScreenPrincipal(UUID sessionId) implements NrPrincipal {
    @Override public Role role() { return Role.SCREEN; }
    @Override public String getName() { return "screen:" + sessionId; }
}

/** Extension point of the cookie filter: one bean per role turns a raw cookie value into a principal. */
public interface RoleTokenAuthenticator {

    /** Role this bean serves. */
    Role role();

    /** Cookie it reads: {@code nr_admin}, {@code nr_player} or {@code nr_screen}. */
    String cookieName();

    /** Principal for a valid, unexpired, unrevoked token; empty otherwise. Never throws for a bad token. */
    Optional<NrPrincipal> authenticate(String rawToken);
}

/** Token primitives shared by every role. */
public interface TokenService {

    /** New opaque token: 32 random bytes, base64url without padding. */
    String newToken();

    /** Lower-case hex SHA-256 of a token; the only form that is stored. */
    String hash(String rawToken);

    /** New recovery code in the form {@code XXXX-XXXX}. */
    String newRecoveryCode();

    /** Lower-case hex HMAC-SHA256 of {@code sessionId + ":" + normalised code} with the configured pepper. */
    String recoveryHash(UUID sessionId, String recoveryCode);

    /** Complete {@code Set-Cookie} header value: HttpOnly, Secure, SameSite=Strict, Path=/, Max-Age until expiry. */
    String cookieHeader(Role role, String rawToken, Instant expiresAt);

    /** {@code Set-Cookie} header value that removes the cookie of a role. */
    String clearCookieHeader(Role role);
}

/** A freshly issued participant credential; the raw values exist only in this object. */
public record IssuedParticipantCredential(UUID participantId, UUID sessionId, String rawToken, String recoveryCode, Instant expiresAt) {}

/** Credentials of anonymous participants (table {@code participant_credentials}). */
public interface ParticipantAuthService {

    /** Revokes every credential of the participant and issues a new token and a new recovery code. */
    IssuedParticipantCredential issueParticipantToken(UUID participantId, UUID sessionId, Instant expiresAt);

    /** Participant principal for a token, empty when unknown, expired or revoked. Updates {@code last_used_at}. */
    Optional<ParticipantPrincipal> authenticate(String rawToken);

    /**
     * Finds the participant by recovery code inside a session, revokes the old token and issues a new one. The
     * recovery code stays the same; {@code recoveryCode} of the result is null.
     *
     * @return empty when the code does not match
     */
    Optional<IssuedParticipantCredential> recoverWithCode(UUID sessionId, String recoveryCode, Instant expiresAt);

    /** Revokes every credential of every participant of a session (finish, cancel, purge). */
    void revokeSession(UUID sessionId);
}

/** SPI implemented by {@code sessions}: what {@code auth} and {@code realtime} must know about sessions. */
public interface SessionAccessResolver {

    /** Session whose stored screen token hash equals the argument and that is not purged; empty otherwise. */
    Optional<UUID> sessionIdForScreenToken(String tokenHash);

    /** True when the session exists and belongs to the admin. */
    boolean isAdminOfSession(UUID adminId, UUID sessionId);

    /** When cookies of a session stop working ({@code game_sessions.expires_at}). */
    Optional<Instant> sessionExpiresAt(UUID sessionId);
}
```

```java
package ua.nure.neurorobot.realtime.service;

import java.util.Set;
import java.util.UUID;

/** Destination families of events.md. */
public enum Audience {
    /** {@code /topic/session.{sessionId}} */
    SESSION,
    /** {@code /user/queue/player} of {@code participantId} */
    PLAYER,
    /** {@code /topic/admin.{sessionId}} */
    ADMIN,
    /** {@code /topic/screen.{sessionId}} */
    SCREEN
}

/**
 * One event to publish.
 *
 * @param sessionId     session the event belongs to
 * @param audiences     where it goes; PLAYER requires {@code participantId}
 * @param participantId addressee of a PLAYER message, otherwise null
 * @param type          event name of events.md, for example {@code attempt.finished}
 * @param data          the {@code data} record of events.md; serialised with the application ObjectMapper
 */
public record RealtimeMessage(UUID sessionId, Set<Audience> audiences, UUID participantId, String type, Object data) {}

/** The only way a module sends something over the socket. */
public interface RealtimePublisher {

    /**
     * Sends the message after the current transaction commits (immediately when there is none); drops it on
     * rollback. Adds the envelope: id, at, sessionVersion.
     */
    void publishAfterCommit(RealtimeMessage message);

    /** Like {@link #publishAfterCommit} but merges with pending messages of the same key inside {@code windowMs}. */
    void publishCoalesced(String key, long windowMs, RealtimeMessage message);

    /** Closes every socket of a principal name (token revoked). */
    void disconnect(String principalName);
}

/** SPI implemented by {@code sessions}: the session version stamped on every envelope. */
public interface SessionVersionSource {

    /** Committed {@code game_sessions.state_version}. */
    long currentVersion(UUID sessionId);
}
```

```java
package ua.nure.neurorobot.worlds.service;

import java.util.List;
import ua.nure.neurorobot.worlds.dto.WorldSummaryDto;
import ua.nure.neurorobot.worlds.dto.WorldViewDto;
import ua.nure.neurorobot.worlds.sdk.LevelDefinition;
import ua.nure.neurorobot.worlds.sdk.ScoringPolicy;
import ua.nure.neurorobot.worlds.sdk.UpgradeDefinition;
import ua.nure.neurorobot.worlds.sdk.WorldAdapter;
import ua.nure.neurorobot.worlds.sdk.WorldManifest;

/** Registry of trusted world versions. Adapters are Spring beans; rows of world_modules are written at startup. */
public interface WorldRegistry {

    /** Validates the manifest and stores it in world_modules when the version is new. */
    void register(WorldAdapter adapter);

    /** @throws ua.nure.neurorobot.infra.error.ApiException WORLD_NOT_FOUND */
    WorldAdapter get(String worldKey, String worldVersion);

    /** Manifests of active worlds, ordered by title. */
    List<WorldManifest> listActive();

    /** @throws IllegalArgumentException with every violation found (ranges, duplicate keys, unknown references) */
    void validateManifest(WorldManifest manifest);
}

/** Rules of a world version, read by the game modules. */
public interface WorldConfigService {

    /** Level of a stage. */
    LevelDefinition getStageDefinition(String worldKey, String worldVersion, int stage);

    /** Shop items sold at a stage. */
    List<UpgradeDefinition> getAllowedUpgrades(String worldKey, String worldVersion, int stage);

    /** Scoring coefficients. */
    ScoringPolicy getScoringPolicy(String worldKey, String worldVersion);

    /** Seed of the scored variant (delegates to the adapter). */
    long getChallengeSeed(String worldKey, String worldVersion, long sessionSeed, int stage, int attemptNo);

    /** Public view of the world for clients. */
    WorldViewDto worldView(String worldKey, String worldVersion);

    /** Short description for lists. */
    WorldSummaryDto worldSummary(String worldKey, String worldVersion);
}
```

```java
package ua.nure.neurorobot.sessions.service;

import java.util.Optional;
import java.util.UUID;
import ua.nure.neurorobot.sessions.dto.PresentationCommandRequest;
import ua.nure.neurorobot.sessions.dto.PresentationDto;
import ua.nure.neurorobot.sessions.dto.SessionSnapshot;

/** World and seed a session is bound to. */
public record SessionWorld(String worldKey, String worldVersion, long sessionSeed) {}

/** Read access to sessions for other modules. */
public interface SessionQuery {

    /** @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND */
    SessionSnapshot snapshot(UUID sessionId);

    /** Session with this join code, whatever its status. */
    Optional<SessionSnapshot> findByCode(String code);

    /** Current state without a lock. */
    SessionState state(UUID sessionId);

    /** Current state under a shared row lock (SELECT ... FOR SHARE); first step of every player command. */
    SessionState lockForPlayerCommand(UUID sessionId);

    /** Time facts for {@link SessionClock}. */
    SessionTiming timing(UUID sessionId);

    /** World and seed of the session. */
    SessionWorld world(UUID sessionId);

    /** @throws ua.nure.neurorobot.infra.error.ApiException SESSION_NOT_FOUND or FORBIDDEN */
    void requireOwnedBy(UUID adminId, UUID sessionId);

    /** {@code <public base URL>/player/join?code=<code>} */
    String joinUrl(String code);
}

/** Storage of leaderboard facts that live in game_sessions; used by {@code scores} only. */
public interface SessionLeaderboardStore {

    /** Current leaderboard_version. @throws ApiException SESSION_NOT_FOUND */
    long leaderboardVersion(UUID sessionId);

    /** Increments and returns {@code leaderboard_version}. */
    long nextLeaderboardVersion(UUID sessionId);

    /** Stores the frozen final table (JSON of LeaderboardView). Allowed once, only when FINISHED. */
    void storeFinalLeaderboard(UUID sessionId, String leaderboardJson);

    /** The frozen final table, when the session is FINISHED. */
    Optional<String> finalLeaderboard(UUID sessionId);
}

/** Result of the presentation command; {@code replayed} adds {@code Idempotent-Replay: true}. */
public record PresentationOutcome(PresentationDto presentation, boolean replayed) {}

/** The lesson presentation on the projector of a session (own version, not a session command). */
public interface SessionPresentationService {
    /** Stored slide and version; slideIndex null when none is shown or the session is FINISHED or CANCELLED. @throws ApiException SESSION_NOT_FOUND */
    PresentationDto presentation(UUID sessionId);
    /** The same for the owning teacher (operation getPresentation). @throws ApiException SESSION_NOT_FOUND, FORBIDDEN */
    PresentationDto ownedPresentation(UUID adminId, UUID sessionId);
    /** @throws ApiException SESSION_NOT_FOUND, FORBIDDEN, COMMAND_ID_REUSED, STATE_VERSION_CONFLICT, SESSION_FINISHED */
    PresentationOutcome setPresentation(UUID adminId, UUID sessionId, PresentationCommandRequest request);
}
```

```java
package ua.nure.neurorobot.participants.service;

import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import ua.nure.neurorobot.participants.dto.ParticipantDto;
import ua.nure.neurorobot.participants.dto.StageProgressDto;
import ua.nure.neurorobot.sessions.service.ParticipantActivity;
import ua.nure.neurorobot.sessions.service.SessionState;

/**
 * A player command on its way through the pipeline (architecture section b.3).
 *
 * @param participantId        from the principal, never from the request body
 * @param commandId            idempotency key chosen by the client
 * @param expectedStateVersion participant state version the client saw
 * @param commandType          stable name, for example {@code PATCH_WEIGHTS}; stored in command_receipts
 * @param request              the request DTO; its canonical JSON gives request_hash
 * @param successStatus        HTTP status of the first answer (200, 201 or 202); stored for replays
 */
public record PlayerCommand(
        UUID participantId, UUID commandId, long expectedStateVersion, String commandType, Object request, int successStatus) {}

/**
 * The locked state a handler works on.
 *
 * @param participantId    the participant
 * @param sessionId        its session
 * @param session          session state under the shared lock
 * @param activity         facts for the guards
 * @param worldKey         world of the session
 * @param worldVersion     world version of the session
 * @param currentModelId   current model, null only before the initial model exists
 * @param walletBalance    balance before the command
 * @param stateVersion     version before the command
 * @param nextStateVersion version the command will commit ({@code stateVersion + 1}); put it into the response
 */
public record PlayerContext(
        UUID participantId,
        UUID sessionId,
        SessionState session,
        ParticipantActivity activity,
        String worldKey,
        String worldVersion,
        UUID currentModelId,
        int walletBalance,
        long stateVersion,
        long nextStateVersion) {}

/**
 * Result of the pipeline.
 *
 * @param status   HTTP status to answer with
 * @param body     response DTO (fresh or stored)
 * @param replayed true when a stored receipt was returned; the controller then adds {@code Idempotent-Replay: true}
 */
public record CommandOutcome<R>(int status, R body, boolean replayed) {}

/** Runs player commands: locks, receipt, version check, handler, one version increment, receipt. */
public interface PlayerCommandExecutor {

    /**
     * @param command      the command
     * @param responseType class of the response DTO, to read a stored receipt
     * @param handler      the owning module's logic; runs under the locks, returns the response DTO
     * @throws ua.nure.neurorobot.infra.error.ApiException STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, or whatever the handler throws
     */
    <R> CommandOutcome<R> execute(PlayerCommand command, Class<R> responseType, Function<PlayerContext, R> handler);
}

/**
 * The mutable head of a participant (participant_state, stage_progress, participants.status). The setters may
 * be called only inside {@link PlayerCommandExecutor#execute} or {@link #mutate}; they never change the version.
 */
public interface ParticipantStateService {

    /** Server-initiated change: locks like a command, runs the change, increments the version once. */
    <R> R mutate(UUID participantId, Function<PlayerContext, R> change);

    /** Makes a model version the current one. */
    void setCurrentModel(UUID participantId, UUID modelId);

    /** Records the RUNNING attempt, or clears it with null. */
    void setActiveAttempt(UUID participantId, UUID attemptId);

    /** Records the unfinished training job, or clears it with null. */
    void setActiveTraining(UUID participantId, UUID trainingJobId);

    /**
     * Adds a signed amount to the balance.
     *
     * @return the new balance
     * @throws ua.nure.neurorobot.infra.error.ApiException INSUFFICIENT_BALANCE when the result would be negative
     */
    int adjustBalance(UUID participantId, int delta);

    /**
     * Counts a scored attempt at a stage.
     *
     * @return the attempt number, 1..3
     * @throws ua.nure.neurorobot.infra.error.ApiException ATTEMPT_LIMIT_REACHED
     */
    int registerAttemptStart(UUID participantId, int stageNo);

    /** Sets the stage to WAITING and the participant status to WAITING (attempts used up, or by request). */
    void markStageWaiting(UUID participantId, int stageNo);
}

/** Read access to participants for other modules. */
public interface ParticipantDirectory {

    /** @throws ua.nure.neurorobot.infra.error.ApiException PARTICIPANT_NOT_FOUND */
    ParticipantDto get(UUID participantId);

    /** Participants of a session in join order. */
    List<ParticipantDto> listBySession(UUID sessionId);

    /** Ids of the participants of a session, for listeners of session events. */
    List<UUID> idsBySession(UUID sessionId);

    /** The stage rows of a participant, one per level. */
    List<StageProgressDto> stages(UUID participantId);

    /** Unlocked read of the state a handler would see; {@code nextStateVersion} equals {@code stateVersion}. */
    PlayerContext context(UUID participantId);

    /** Session of a participant. */
    UUID sessionIdOf(UUID participantId);

    /** @throws ua.nure.neurorobot.infra.error.ApiException PARTICIPANT_NOT_FOUND when not in that session */
    void requireInSession(UUID participantId, UUID sessionId);
}
```

```java
package ua.nure.neurorobot.models.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.ai.ModelParameters;
import ua.nure.neurorobot.ai.ModelSnapshot;
import ua.nure.neurorobot.models.dto.ModelDto;
import ua.nure.neurorobot.models.dto.ModelVersionSummaryDto;

/** Read access to model versions for other modules. Every method checks that the model belongs to the participant. */
public interface ModelQuery {

    /** Current model. @throws ua.nure.neurorobot.infra.error.ApiException NO_MODEL */
    ModelDto current(UUID participantId);

    /** One version. @throws ua.nure.neurorobot.infra.error.ApiException MODEL_NOT_FOUND */
    ModelDto get(UUID participantId, UUID modelId);

    /** One version in engine form, for simulation and training. */
    ModelSnapshot snapshot(UUID participantId, UUID modelId);

    /** History, newest first. */
    List<ModelVersionSummaryDto> history(UUID participantId);
}

/** Model changes made on behalf of other modules; call inside a player command or a state mutation. */
public interface ModelCommands {

    /** Stores the result of a training job as a TRAINED version whose parent is the current model, and makes it current. */
    ModelDto appendTrained(UUID participantId, UUID trainingJobId, ModelParameters parameters);

    /** Adds inputs (SENSOR upgrade): new UPGRADE version with zero weights for the new inputs, made current. */
    ModelDto extendObservations(UUID participantId, List<String> addedObservationKeys);
}
```

```java
package ua.nure.neurorobot.wallet.service;

import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/** The ledger. Every change of a balance is one immutable row; a repeated idempotency key changes nothing. */
public interface WalletService {

    /** Adds currency. Returns the existing transaction when the key was used before. */
    WalletTransactionDto grant(
            UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType, UUID sourceId, String idempotencyKey);

    /**
     * Removes currency.
     *
     * @throws ua.nure.neurorobot.infra.error.ApiException INSUFFICIENT_BALANCE
     */
    WalletTransactionDto spend(
            UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType, UUID sourceId, String idempotencyKey);

    /** Current balance. */
    int balance(UUID participantId);

    /** Transactions, newest first. */
    List<WalletTransactionDto> history(UUID participantId);

    /** Keys of the SENSOR upgrades the participant bought, in manifest order; empty when none. */
    List<String> ownedUpgradeKeys(UUID participantId);
}

/**
 * A bought training pack.
 *
 * @param purchaseId  row of purchases
 * @param packKey     the pack
 * @param episodes    episodes it pays for
 * @param price       currency charged, 0 for a free pack
 * @param transaction the charge, null for a free pack
 * @param balance     balance after the charge
 */
public record PackPurchase(UUID purchaseId, String packKey, int episodes, int price, WalletTransactionDto transaction, int balance) {}

/** Sales of training packs, used by {@code training} inside the startTraining command. */
public interface TrainingPackSales {

    /**
     * Checks the catalogue, the stage and the per-stage limit, charges the price and records the purchase.
     *
     * @throws ua.nure.neurorobot.infra.error.ApiException PACK_NOT_AVAILABLE, PACK_LIMIT_REACHED, INSUFFICIENT_BALANCE
     */
    PackPurchase buy(PlayerContext context, String packKey, UUID commandId);

    /** Returns the price of a failed job (reason REFUND, key {@code refund:<jobId>}); null when the price was 0. */
    WalletTransactionDto refund(UUID participantId, UUID trainingJobId, int amount);
}

/**
 * Facts of a settled attempt the earning rules need.
 *
 * @param attemptId             the attempt
 * @param stageNo               its stage
 * @param success               goal reached
 * @param firstSettledOfStage   no earlier attempt of this stage was settled
 * @param firstSuccessOfStage   no earlier attempt of this stage succeeded
 * @param improvedPreviousBest  it beats an existing best of the stage
 * @param collectedRewardIds    bonus items collected in this run
 */
public record AttemptRewardInput(
        UUID attemptId,
        int stageNo,
        boolean success,
        boolean firstSettledOfStage,
        boolean firstSuccessOfStage,
        boolean improvedPreviousBest,
        List<String> collectedRewardIds) {}

/** Earning rules of the world's EconomyPolicy, used by {@code attempts} when it settles an attempt. */
public interface AttemptRewards {

    /** Grants what the rules give for this attempt, each grant under its own idempotency key. @return currency granted */
    int grantForAttempt(UUID participantId, AttemptRewardInput input);
}
```

```java
package ua.nure.neurorobot.scores.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import ua.nure.neurorobot.scores.dto.LeaderboardView;
import ua.nure.neurorobot.scores.dto.PlayerScoresDto;
import ua.nure.neurorobot.scores.dto.StageScoreDto;

/** A settled attempt as scoring needs it. Quality and speed are null unless successful. */
public record SettledAttempt(
        UUID sessionId,
        UUID participantId,
        UUID attemptId,
        int stageNo,
        int attemptNo,
        boolean success,
        BigDecimal quality,
        BigDecimal speed,
        BigDecimal combined,
        int simulatedTicks,
        Instant finishedAt) {}

/** What a settled attempt changed. */
public record BestScoreUpdate(boolean firstSuccessOfStage, boolean newBest, boolean improvedPreviousBest) {}

/** Rating bookkeeping (best_stage_scores) and the three tables. */
public interface ScoreService {

    /**
     * Compares a settled attempt with the participant's best of the stage (order: combined, quality, fewer
     * ticks, earlier attempt), stores it when better, and schedules a leaderboard publication.
     */
    BestScoreUpdate updateBest(SettledAttempt attempt);

    /** Live leaderboard of a session, or the frozen one after the finish. */
    LeaderboardView sessionLeaderboard(UUID sessionId);

    /** Builds, stores and publishes the final leaderboard. Called by the listener of SessionFinished. */
    LeaderboardView freezeFinal(UUID sessionId);
}

/** Read access to scores for other modules. */
public interface ScoreQuery {

    /** A participant's own scores; finalStanding is filled only after the finish. */
    PlayerScoresDto playerScores(UUID participantId);

    /** Best attempts per stage of a participant. */
    List<StageScoreDto> stageScores(UUID participantId);
}
```

```java
package ua.nure.neurorobot.training.service;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import ua.nure.neurorobot.training.dto.TrainingJobDto;
import ua.nure.neurorobot.worlds.sdk.TrainingStrategy;

/** Read access to training jobs for {@code sync}. */
public interface TrainingQuery {

    /** The QUEUED, RUNNING or PAUSED job of a participant, without episodes. */
    Optional<TrainingJobDto> active(UUID participantId);

    /** The most recently finished job of a participant, without episodes. */
    Optional<TrainingJobDto> lastFinished(UUID participantId);

    /** Strategy of the participant's latest job. */
    Optional<TrainingStrategy> lastStrategy(UUID participantId);

    /** Jobs started per strategy in a session. */
    Map<TrainingStrategy, Integer> strategyCounts(UUID sessionId);

    /** COMPLETED jobs in a session. */
    int completedJobs(UUID sessionId);
}
```

```java
package ua.nure.neurorobot.attempts.service;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import ua.nure.neurorobot.attempts.dto.ActiveAttemptDto;
import ua.nure.neurorobot.attempts.dto.AttemptDto;

/** Totals over the attempts of a session, for the dashboard. */
public record AttemptTotals(int attempts, int successful, int collisions, int dangerousDecisions, int otherMistakes) {}

/** Read access to attempts for {@code sync}. */
public interface AttemptQuery {

    /** The RUNNING attempt with its last confirmed state. */
    Optional<ActiveAttemptDto> active(UUID participantId);

    /** Attempts of a participant ordered by stage and attempt number; {@code stage} null for all. */
    List<AttemptDto> list(UUID participantId, Integer stage);

    /** Totals of a session. */
    AttemptTotals totals(UUID sessionId);
}
```

```java
package ua.nure.neurorobot.sync.service;

import java.util.UUID;
import ua.nure.neurorobot.sync.dto.AdminDashboard;
import ua.nure.neurorobot.sync.dto.PlayerSnapshot;
import ua.nure.neurorobot.sync.dto.ScreenSessionResponse;

/** Assembles authoritative snapshots from the query ports of the other modules. Read-only transactions. */
public interface SnapshotSyncService {

    /** Everything a participant's client needs after a reconnect. */
    PlayerSnapshot makePlayerSnapshot(UUID participantId);

    /** The teacher's view of a session the admin owns. */
    AdminDashboard makeAdminSnapshot(UUID adminId, UUID sessionId);

    /** The projector's view of a session. */
    ScreenSessionResponse makeScreenSnapshot(UUID sessionId);
}
```

```java
package ua.nure.neurorobot.events.service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import ua.nure.neurorobot.events.api.DomainEvent;

/** One stored row of game_events. */
public record GameEventRecord(long id, UUID sessionId, UUID participantId, String actor, String eventType, String payloadJson, Instant createdAt) {}

/** The analytics and diagnostics journal. Payloads are the event records as JSON; they never contain secrets. */
public interface EventService {

    /** Appends one event (event_type from the table in architecture section c.6). */
    void append(DomainEvent event);

    /** Events of a session with {@code id > afterId}, ascending, at most {@code limit}. */
    List<GameEventRecord> query(UUID sessionId, long afterId, int limit);

    /** Number of events per event_type in a session. */
    Map<String, Long> aggregate(UUID sessionId);
}
```

```java
package ua.nure.neurorobot.infra.error;

/** The only exception a service throws for an expected failure; turned into problem details by the advice. */
public class ApiException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final ProblemCode code;
    private final Long currentStateVersion;

    /**
     * @param code   machine-readable code, decides the HTTP status
     * @param detail safe human-readable text
     */
    public ApiException(ProblemCode code, String detail) {
        this(code, detail, null);
    }

    /** For STATE_VERSION_CONFLICT: also reports the version the server has. */
    public ApiException(ProblemCode code, String detail, Long currentStateVersion) {
        super(detail);
        this.code = code;
        this.currentStateVersion = currentStateVersion;
    }

    /** The problem code. */
    public ProblemCode code() {
        return code;
    }

    /** The server's state version, or null. */
    public Long currentStateVersion() {
        return currentStateVersion;
    }
}
```

`ProblemCode` is the enum of `openapi.yaml` with one extra method `int httpStatus()` that returns
the status of table b.6.

### c.6 Application events one module publishes for another

Catalogue package `ua.nure.neurorobot.events.api`, owned by S1. Enum-valued fields are carried as
the enum name (`String`) because the catalogue is below every module that owns an enum.

```java
package ua.nure.neurorobot.events.api;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/** Something that happened in a session and was committed (or is about to commit in the same transaction). */
public sealed interface DomainEvent
        permits SessionEvent, ParticipantEvent, ModelEvent, TrainingEvent, AttemptEvent, WalletEvent, ScoreEvent {

    /** Session the event belongs to. */
    UUID sessionId();

    /** Application clock at publication. */
    Instant occurredAt();
}

/** Life-cycle events of a session. {@code adminId} is null when the system acted (expiry). */
public sealed interface SessionEvent extends DomainEvent
        permits SessionCreated, SessionStarted, SessionPaused, SessionResumed, StageUnlocked, SessionFinished, SessionCancelled {

    /** The teacher who issued the command, or null. */
    UUID adminId();

    /** Session version after the command. */
    long sessionVersion();
}

/** A session was created in LOBBY. */
public record SessionCreated(UUID sessionId, UUID adminId, long sessionVersion, String worldKey, String worldVersion, Instant occurredAt)
        implements SessionEvent {}

/** LOBBY became ACTIVE at stage 1. */
public record SessionStarted(UUID sessionId, UUID adminId, long sessionVersion, Instant occurredAt) implements SessionEvent {}

/** Global pause began. */
public record SessionPaused(UUID sessionId, UUID adminId, long sessionVersion, Instant occurredAt) implements SessionEvent {}

/** Global pause ended after {@code pausedForMs}. */
public record SessionResumed(UUID sessionId, UUID adminId, long sessionVersion, long pausedForMs, Instant occurredAt)
        implements SessionEvent {}

/** {@code closedStage} was closed for everyone and {@code openedStage} opened. */
public record StageUnlocked(UUID sessionId, UUID adminId, long sessionVersion, int closedStage, int openedStage, Instant occurredAt)
        implements SessionEvent {}

/** The session ended normally; {@code closedStage} is the stage that was open. */
public record SessionFinished(UUID sessionId, UUID adminId, long sessionVersion, int closedStage, Instant occurredAt)
        implements SessionEvent {}

/** The session was abandoned or expired; {@code closedStage} is 0 when it never started. */
public record SessionCancelled(UUID sessionId, UUID adminId, long sessionVersion, int closedStage, Instant occurredAt)
        implements SessionEvent {}

/** Events about one participant's presence and identity. */
public sealed interface ParticipantEvent extends DomainEvent
        permits ParticipantJoined, ParticipantRecovered, ParticipantConnectionChanged {

    /** The participant. */
    UUID participantId();
}

/** A participant row, its state and its stage rows were created; {@code sessionStage} is the session stage at that moment. */
public record ParticipantJoined(UUID sessionId, UUID participantId, int sessionStage, Instant occurredAt) implements ParticipantEvent {}

/** A participant returned with the recovery code; the previous token was revoked. */
public record ParticipantRecovered(UUID sessionId, UUID participantId, Instant occurredAt) implements ParticipantEvent {}

/** The first socket of a participant connected, or the last one disconnected. Published by {@code realtime}. */
public record ParticipantConnectionChanged(UUID sessionId, UUID participantId, boolean connected, Instant occurredAt)
        implements ParticipantEvent {}

/** Events about model versions. */
public sealed interface ModelEvent extends DomainEvent permits ModelVersionCreated {}

/** A new model version was stored and made current. {@code origin} is a ModelOrigin name. */
public record ModelVersionCreated(UUID sessionId, UUID participantId, UUID modelId, int revision, String origin, int stageNo, Instant occurredAt)
        implements ModelEvent {}

/** Events about training jobs. */
public sealed interface TrainingEvent extends DomainEvent permits TrainingStarted, TrainingFinished {}

/** A job was bought and queued. {@code strategy} is a TrainingStrategy name. */
public record TrainingStarted(
        UUID sessionId, UUID participantId, UUID jobId, String strategy, String packKey, int episodes, int cost, Instant occurredAt)
        implements TrainingEvent {}

/** A job reached COMPLETED, FAILED or CANCELLED ({@code status}); {@code outputModelId} is null unless COMPLETED. */
public record TrainingFinished(
        UUID sessionId, UUID participantId, UUID jobId, String status, int completedEpisodes, UUID outputModelId, Instant occurredAt)
        implements TrainingEvent {}

/** Events about scored attempts. */
public sealed interface AttemptEvent extends DomainEvent permits AttemptStarted, AttemptFinished {}

/** A scored attempt started with a frozen model. */
public record AttemptStarted(
        UUID sessionId, UUID participantId, UUID attemptId, int stageNo, int attemptNo, UUID modelId, Instant occurredAt)
        implements AttemptEvent {}

/** A scored attempt was settled. {@code status} is SUCCESS, FAILURE or ABORTED; {@code combinedScore} is null for ABORTED. */
public record AttemptFinished(
        UUID sessionId,
        UUID participantId,
        UUID attemptId,
        int stageNo,
        int attemptNo,
        String status,
        BigDecimal combinedScore,
        boolean newBest,
        Instant occurredAt)
        implements AttemptEvent {}

/** Events about currency. */
public sealed interface WalletEvent extends DomainEvent permits WalletChanged, UpgradePurchased {}

/** One ledger row was written. {@code reason} is a WalletReason name. */
public record WalletChanged(
        UUID sessionId, UUID participantId, UUID transactionId, int amount, String reason, int balanceAfter, Instant occurredAt)
        implements WalletEvent {}

/** A shop item was bought. */
public record UpgradePurchased(UUID sessionId, UUID participantId, UUID purchaseId, String upgradeKey, int price, Instant occurredAt)
        implements WalletEvent {}

/** Events about the rating. */
public sealed interface ScoreEvent extends DomainEvent permits LeaderboardChanged {}

/** A new leaderboard version exists; {@code finalTable} is true for the frozen final table. */
public record LeaderboardChanged(UUID sessionId, long leaderboardVersion, boolean finalTable, Instant occurredAt) implements ScoreEvent {}
```

Publishers and consumers. "In tx" is a synchronous `@EventListener` with the given `@Order` in the
publisher's transaction; "after commit" is `@TransactionalEventListener(AFTER_COMMIT)`.

| Event | Publisher | Consumers (order) and what they do |
|---|---|---|
| `SessionCreated` | `sessions` | journal |
| `SessionStarted` | `sessions` | `participants` in tx (30): stage 1 `OPEN`, status `PLAYING`, `current_stage = 1`; `scores` in tx (60): leaderboard publication |
| `SessionPaused` | `sessions` | `attempts` after commit: ticker stops scheduling ticks of the session; `training` after commit: stop flag for the session's jobs, each stores a checkpoint and becomes `PAUSED` |
| `SessionResumed` | `sessions` | `attempts` after commit: ticker resumes from `current_state`; `training` after commit: `PAUSED` jobs go back to `QUEUED` in their original order |
| `StageUnlocked` | `sessions` | `attempts` in tx (10): `RUNNING` attempts of the closed stage become `ABORTED` (`STAGE_CLOSED`); `training` in tx (20): marks the session's unfinished jobs for finalisation (the worker finalises after the current episode: `COMPLETED` with the episodes done, or `CANCELLED` with a refund when none was done); `participants` in tx (30): closed stage `CLOSED`, opened stage `OPEN`, `current_stage`, status `PLAYING`; `scores` in tx (60): leaderboard publication |
| `SessionFinished` | `sessions` | `attempts` in tx (10): abort (`SESSION_FINISHED`); `training` in tx (20): unfinished jobs `CANCELLED` (`SESSION_FINISHED`), no model is produced; `participants` in tx (30): open stages `CLOSED`, status `FINISHED`, `current_stage` = the closed stage + 1; `scores` in tx (60): `freezeFinal` |
| `SessionCancelled` | `sessions` (command or expiry job) | as `SessionFinished`, without `freezeFinal`; `auth` after commit: `revokeSession` |
| `ParticipantJoined` | `participants` | `models` in tx (40): INITIAL model with the level's default architecture and seeded weights, made current; `wallet` in tx (50): `START_BUDGET`, key `start`; `scores` in tx (60): leaderboard publication |
| `ParticipantRecovered` | `participants` | `realtime` after commit: closes sockets of the participant (old token) |
| `ParticipantConnectionChanged` | `realtime` | `participants` (own transaction): `connected`, `last_seen_at`, then `participant.status` to the admin |
| `ModelVersionCreated` | `models` | journal |
| `TrainingStarted`, `TrainingFinished` | `training` | journal |
| `AttemptStarted`, `AttemptFinished` | `attempts` | journal |
| `WalletChanged`, `UpgradePurchased` | `wallet` | journal |
| `LeaderboardChanged` | `scores` | journal |

Every event is also stored by the journal listener of `events` (in tx, lowest precedence) with
this `event_type` (names of specification section 24.1) and actor:

| Record | `event_type` | `actor` |
|---|---|---|
| `SessionCreated`, `SessionStarted`, `SessionPaused`, `SessionResumed`, `SessionFinished` | `session_created`, `session_started`, `session_paused`, `session_resumed`, `session_finished` | `ADMIN` |
| `StageUnlocked` | `stage<n>_completed`, n = the closed stage | `ADMIN` |
| `SessionCancelled` | `session_cancelled` | `ADMIN`, or `SYSTEM` when `adminId` is null |
| `ParticipantJoined`, `ParticipantRecovered` | `participant_joined`, `participant_reconnected` | `PLAYER` |
| `ParticipantConnectionChanged` | `participant_online`, `participant_offline` | `SYSTEM` |
| `ModelVersionCreated` | `architecture_changed` for origin `ARCHITECTURE`; `weight_changed` for `MANUAL_WEIGHTS`; `model_created` otherwise | `PLAYER` (`SYSTEM` for `INITIAL` and `TRAINED`) |
| `TrainingStarted` | `training_started` (payload holds the strategy: it is also the `strategy_selected` fact) | `PLAYER` |
| `TrainingFinished` | `training_completed` | `SYSTEM` |
| `AttemptStarted` | `attempt_started` | `PLAYER` |
| `AttemptFinished` | `attempt_finished` (SUCCESS), `attempt_failed` (FAILURE), `attempt_aborted` (ABORTED) | `SYSTEM` |
| `WalletChanged`, `UpgradePurchased` | `wallet_changed`, `upgrade_purchased` | `SYSTEM`, `PLAYER` |
| `LeaderboardChanged` | `leaderboard_changed` | `SYSTEM` |

---

## (d) State machines

### d.1 Session

States are the combinations of `status`, `current_stage` and `paused` that
`ck_session_stage_matches_status` and `ck_session_pause_only_active` allow.

| State | `status` | `current_stage` | `paused` |
|---|---|---|---|
| `LOBBY` | LOBBY | 0 | false |
| `STAGE_n`, n = 1..5 | ACTIVE | n | false |
| `STAGE_n_PAUSED`, n = 1..5 | ACTIVE | n | true |
| `FINISHED` | FINISHED | the level that was open + 1 (2..6) | false |
| `CANCELLED` | CANCELLED | unchanged | false |

Transitions. An empty cell is `409 ILLEGAL_TRANSITION`. Every legal transition adds one to
`state_version`, writes one `session_control_events` row and publishes one event.

| Command | `LOBBY` | `STAGE_n` | `STAGE_n_PAUSED` | `FINISHED`, `CANCELLED` |
|---|---|---|---|---|
| `START` | `STAGE_1` | | | |
| `PAUSE` | | `STAGE_n_PAUSED` | | |
| `RESUME` | | | `STAGE_n` | |
| `UNLOCK` (stage n + 1) | | `STAGE_(n+1)` | `STAGE_(n+1)_PAUSED` | |
| `FINISH` | | `FINISHED`, stage n + 1 | `FINISHED`, stage n + 1 | |
| `CANCEL` | `CANCELLED` | `CANCELLED` | `CANCELLED` | |

`UNLOCK` exists for every n below the number of levels of the session's world (5 for `robotics`
1.1.0, read from the manifest). At the last level, and for a requested stage that is not the
current stage plus one, the command pipeline answers `409 ILLEGAL_TRANSITION`: it is the place that
knows the world. There is no setting for the number of levels: the teacher opens the next level or
finishes, at any level, paused or not.

Levels run, `L`: the number the rating divides by (`robotics-world-v1.md` section 13). It is
derived from `status` and `current_stage` and stored nowhere else: LOBBY 0; ACTIVE `current_stage`;
FINISHED `current_stage - 1`; CANCELLED `current_stage`. One function per tier computes it:
`sessions.service.SessionLevels.levelsRun(status, stage)` and `levelsRun(status, stage)` of
`frontend/src/utils/sessionLevels.ts`. Whether a session is over is told by its status (FINISHED or
CANCELLED), never by a stage number, and again by one function per tier:
`sessions.service.SessionLevels.isOver(status)`, which `participants`, `wallet`, `scores` and the
state machine call, and `isSessionOver(status)` of `frontend/src/utils/sessionLevels.ts`.

Schema (`V3__levels.sql`): `current_stage` is 0..6 on `game_sessions` and `participant_state`
(`ck_session_current_stage`, `ck_state_current_stage`); `stage_no` is 1..5 on `stage_progress`,
`model_versions`, `training_jobs`, `attempts`, `purchases` and `best_stage_scores`
(`ck_<table>_stage_no`); `ck_session_stage_matches_status` allows LOBBY with stage 0, ACTIVE with
stage 1 to 5, FINISHED with stage 2 to 6 and CANCELLED with any stage. The join creates one
`stage_progress` row per level of the world. `V3` also deletes the sessions and the
`world_modules` row of `robotics` 1.0.0, whose finished sessions all stored stage 3.

Side effects in the same transaction: `START` sets `started_at`; `PAUSE` sets `pause_started_at`
and `pause_message`; `RESUME`, and `FINISH` or `CANCEL` from a paused state, add the running pause
to `pause_total_ms` and clear `pause_started_at` and `pause_message`; `FINISH` and `CANCEL` set
`ended_at`. The system applies `CANCEL` (control event `EXPIRE`) to a `LOBBY` or `ACTIVE` session
whose `expires_at` has passed.

Realtime event per command: `START` and `UNLOCK` give `session.updated`; `PAUSE` gives
`session.paused`; `RESUME` gives `session.resumed`; `FINISH` and `CANCEL` give `session.finished`.

### d.2 Guards

Each guard checks its rows from top to bottom and answers with the first reason that applies.

| Condition | Reason | `canBuy` | `canEditArchitecture` | `canEditWeights` | `canTrain` | `canStartAttempt` |
|---|---|---|---|---|---|---|
| status is FINISHED or CANCELLED | `SESSION_FINISHED` | x | x | x | x | x |
| status is LOBBY | `SESSION_NOT_ACTIVE` | x | x | x | x | x |
| session is paused | `SESSION_PAUSED` | x | x | x | x | x |
| participant stage differs from session stage, or stage status is not `OPEN` | `STAGE_NOT_OPEN` | x | x | x | x | x |
| a scored attempt is `RUNNING` | `ATTEMPT_RUNNING` | x | x | x | x | x |
| a training job is unfinished | `TRAINING_ACTIVE` | x | x | x | x | x |
| the level has no editable weight selector | `WEIGHT_NOT_EDITABLE` | | | x | | |
| no current model | `NO_MODEL` | | | x | x | x |
| `attemptsUsed >= maxAttempts` | `ATTEMPT_LIMIT_REACHED` | | | | | x |

`canJoin`: status FINISHED or CANCELLED gives `SESSION_NOT_JOINABLE`; `participantCount >=
maxParticipants` gives `SESSION_FULL`; otherwise allowed (LOBBY and ACTIVE, paused or not).
Rollback uses `canEditArchitecture`. Reads (snapshot, history, replay, diff, trace, shop, wallet)
are always allowed, also while paused and after the finish.

### d.3 Stage progress of a participant (`stage_progress.status`)

| From | Event | To |
|---|---|---|
| `LOCKED` | the session reaches this stage (`START` for stage 1, `UNLOCK` for every later stage), or the participant joins while the session is at this stage | `OPEN` |
| `LOCKED` | the participant joins while the session is already past this stage | `CLOSED` |
| `OPEN` | `completeStage`, or the last allowed attempt of the stage is settled | `WAITING` |
| `OPEN`, `WAITING` | the next stage is unlocked, or the session is finished or cancelled | `CLOSED` |

Participant status (`participants.status`): `JOINED` and `READY` alternate in the lobby (`setReady`);
`START`, joining an ACTIVE session, and `UNLOCK` give `PLAYING`; a stage becoming `WAITING` gives
`WAITING`; `FINISH` and `CANCEL` give `FINISHED` and set the participant's stage to the closed stage
plus one. Presence (`connected`) is independent of the status.

### d.4 Scored attempt (`attempts.status`)

| From | Event | To | `end_reason` | Effects in the same transaction |
|---|---|---|---|---|
| (none) | `startAttempt` passes `canStartAttempt` | `RUNNING` | | `attempt_no = attempts_used + 1`, model id, seed and digest frozen, `active_attempt_id` set, version + 1 |
| `RUNNING` | a tick that does not end the run | `RUNNING` | | one `attempt_steps` row, `current_state`, counters; no participant version change |
| `RUNNING` | the tick reaches the goal | `SUCCESS` | `GOAL` | scores computed by the world; `ScoreService.updateBest`; `AttemptRewards.grantForAttempt`; `active_attempt_id` cleared; stage `WAITING` when it was the last attempt; version + 1 |
| `RUNNING` | the tick repeats an earlier full state, or the tick limit is reached | `FAILURE` | `LOOP`, `TICK_LIMIT` | `combined_score = 0`; participation grant; otherwise as above |
| `RUNNING` | `StageUnlocked` or `SessionFinished`/`SessionCancelled` | `ABORTED` | `STAGE_CLOSED`, `SESSION_FINISHED` | no score, no grant; the attempt number stays used; `active_attempt_id` cleared |
| `RUNNING` | the session is paused | `RUNNING` | | no tick is executed until `SessionResumed` |

`SUCCESS`, `FAILURE` and `ABORTED` are final; the database rejects any update of a settled attempt.

### d.5 Training job (`training_jobs.status`)

| From | Event | To | Effects |
|---|---|---|---|
| (none) | `startTraining` passes `canTrain`; the pack is bought | `QUEUED` | `active_training_job_id` set, version + 1 |
| `QUEUED` | a worker is free and the session can advance | `RUNNING` | `started_at`; `training.progress` |
| `RUNNING` | session paused | `PAUSED` | checkpoint stored after the current episode; `training.progress` |
| `PAUSED` | session resumed | `QUEUED` | continues from the checkpoint |
| `RUNNING` | all episodes done, or the time limit was reached with at least one episode | `COMPLETED` | `ModelCommands.appendTrained`; `active_training_job_id` cleared; version + 1; `model.updated`, `training.finished` |
| `RUNNING`, `PAUSED`, `QUEUED` | the stage was unlocked | `COMPLETED` when at least one episode is done, else `CANCELLED` (`STAGE_CLOSED`) with a refund | as above |
| `RUNNING` | a parameter became NaN or infinite, the time limit was reached before the first episode ended, or an unexpected error | `FAILED` (`NON_FINITE_VALUE`, `TIME_LIMIT`, `INTERNAL`) | no model; refund; `active_training_job_id` cleared; version + 1; `training.finished` |
| any unfinished | the session was finished or cancelled | `CANCELLED` (`SESSION_FINISHED`) | no model, no refund |

---

## (e) Invariants of specification section 17.4 and where each is enforced

| # | Invariant | Database | Service | State machine |
|---|---|---|---|---|
| 1 | The server is the only source of scores, rating and the right to start a scored attempt | score columns are filled only by the settling `UPDATE`; `ck_attempt_scores`; a settled attempt cannot change (`trg_attempts_frozen_inputs`) | no request DTO has a score, mistake or tick field; `AttemptService` computes through `WorldAdapter.score`; `ScoreService.updateBest` is the only writer of `best_stage_scores` | `canStartAttempt` |
| 2 | A scored attempt uses an immutable model version and a fixed seed | `trg_model_versions_immutable`; `trg_attempts_frozen_inputs` (model, seed, digest, world, numbering); `fk_attempt_model_same_owner` | `startAttempt` copies `current_model_id` and the challenge seed once; the ticker reads the model by `attempts.model_id` only | |
| 3 | No two active scored attempts of one participant | `uq_one_active_attempt_per_player` | `participant_state` row lock in the command pipeline | `canStartAttempt` (`ATTEMPT_RUNNING`) |
| 4 | At most 3 scored attempts per stage; a repeated request does not spend an attempt | `attempts_attempt_no_check` (1..3), `UNIQUE (participant_id, stage_no, attempt_no)`, `stage_progress.attempts_used` 0..3; `uq_attempt_command`; `command_receipts` primary key | `ParticipantStateService.registerAttemptStart`; receipt replay in `PlayerCommandExecutor` | `canStartAttempt` (`ATTEMPT_LIMIT_REACHED`) |
| 5 | Editing and training are blocked during an active scored run and during the global pause | `ck_state_one_activity`; `uq_one_active_training_per_player` | session row `FOR SHARE` in every player command, so a pause cannot interleave; ticker and workers check `SessionClock.canAdvance` | `canEditArchitecture`, `canEditWeights`, `canTrain`, `canBuy` (`ATTEMPT_RUNNING`, `TRAINING_ACTIVE`, `SESSION_PAUSED`) |
| 6 | Player and world data are checked to belong to one session | composite foreign keys `fk_*_same_owner`, `fk_best_attempt_same_owner_stage`, `participant_credentials (participant_id, session_id)`; `attempts` and `game_sessions` reference `world_modules` | ids of the caller come from the principal; `SessionQuery.requireOwnedBy`, `ParticipantDirectory.requireInSession`, `ModelQuery` owner checks; subscription rules of `realtime` | |
| 7 | After the session is finished, models, purchases and attempts cannot change | `ck_session_ended`, `ck_session_final_table`; append-only triggers | listeners of `SessionFinished` abort attempts and cancel jobs in the finishing transaction | every guard answers `SESSION_FINISHED`; no transition leaves `FINISHED` or `CANCELLED` |
| 8 | Worlds are installed by the development team; no participant code is executed | `world_modules` is written only at startup | no route writes worlds or accepts code; manifests are data; adapters are compiled classes registered as beans; JSON input is bound to typed DTOs only | |
| 9 | One live session per admin (16.1) | `uq_one_live_session_per_admin` | `createSession` answers `ACTIVE_SESSION_EXISTS` | |
| 10 | Unique command and idempotency keys (20.1) | `command_receipts` primary key; `uq_attempt_command`; `uq_control_event_command`; `uq_session_create_command`; `uq_participant_join_command`; `UNIQUE (participant_id, idempotency_key)` on `wallet_transactions`, `purchases`, `training_jobs` | replay logic of section b.3; wallet returns the existing row for a known key | |
| 11 | Currency, training reward and rating are three separate systems (11) | separate columns and tables; `ck_wallet_sign` | `WorldAdapter.score` receives no wallet or reward data; `reward_sum` is diagnostic only | |
| 12 | Aliases are unique inside a session (16.1) | `uq_participant_alias` on `lower(alias)` | `joinSession` answers `ALIAS_TAKEN` | `canJoin` |
| 13 | A presentation is set only by the teacher who owns the session, only while it is LOBBY or ACTIVE, slide 0..99 | `ck_session_presentation_slide`, `ck_session_presentation_version` | `DefaultSessionPresentationService` (owner check, `SESSION_FINISHED`; the read answers `slideIndex` null for an ended session) | |

---

## (f) Frontend map

One Vite application in `frontend/`. Layout of `src/`:
`types/` (API types), `services/` (the only place that imports axios or the STOMP client),
`hooks/` (all logic and request state), `context/` (shared values, no prop drilling),
`components/` (output-only `.tsx`: props in, JSX out, no data fetching, no business rule),
`pages/{player,admin,screen}/` (route components that connect hooks to components),
`utils/` (pure functions), `constants/` (fixed values), `styles/` (SCSS tokens and mixins).
No Redux: shared state is a context with a reducer and a dispatch function.

`src/types/api.d.ts` is generated from `docs/contracts/openapi.yaml` with `openapi-typescript`
(S1 pins the version and adds the script `yarn gen:api`); `src/types/index.ts` re-exports every
schema under its name (`export type PlayerSnapshot = components['schemas']['PlayerSnapshot']`) and
holds the event types of `events.md` verbatim (`src/types/events.ts`). No hand-written copy of a DTO.

Owners: S1 skeleton; `feature/05-ui-kit`; `feature/13-player-app`; `feature/14-admin-app`;
`feature/15-screen-app`.

### f.1 Services (`src/services/*.ts`)

Every function returns the response body; a non-2xx answer rejects with `ApiProblem`. Functions
that send a command take the complete request DTO (the hook supplies `commandId` and
`expectedStateVersion`). All paths are relative to `/api/v1`.

```ts
// ---- httpClient.ts (S1) ----------------------------------------------------------------------
/** The shared axios instance: baseURL /api/v1, withCredentials, XSRF cookie and header names set. */
export declare const http: import('axios').AxiosInstance;
/** Calls GET /csrf once per page load; every mutating service awaits it first. */
export declare function ensureCsrf(): Promise<void>;
/** A new UUID for a user intent; the same value is reused when that intent is retried. */
export declare function newCommandId(): string;
/** Error of a non-2xx answer, built from the problem-details body. */
export declare class ApiProblem extends Error {
  readonly status: number;
  readonly code: ProblemCode;
  readonly problem: ProblemDetail;
}
/** Type guard, optionally for one code. */
export declare function isApiProblem(error: unknown, code?: ProblemCode): error is ApiProblem;

// ---- realtimeClient.ts (feature/05-ui-kit) ---------------------------------------------------
export type RealtimeRole = 'player' | 'admin' | 'screen';
export type ConnectionStatus = 'idle' | 'connecting' | 'online' | 'reconnecting' | 'offline';
export interface RealtimeClient {
  readonly status: ConnectionStatus;
  connect(): void;
  disconnect(): void;
  /** Subscribes to one destination of events.md; returns the unsubscribe function. */
  subscribe(destination: string, onEvent: (event: NeuroRobotEvent) => void): () => void;
  onStatus(listener: (status: ConnectionStatus) => void): () => void;
}
/** STOMP 1.2 over wss://<host>/ws?role=<role>, heart-beat 10 s, reconnect with backoff 1 s to 10 s. */
export declare function createRealtimeClient(role: RealtimeRole): RealtimeClient;
export declare function sessionTopic(sessionId: string): string; // /topic/session.{id}
export declare function adminTopic(sessionId: string): string; // /topic/admin.{id}
export declare function screenTopic(sessionId: string): string; // /topic/screen.{id}
export declare const PLAYER_QUEUE: '/user/queue/player';

// ---- participantService.ts (feature/13-player-app) -------------------------------------------
export declare function lookupSessionByCode(code: string): Promise<SessionLookupResponse>;
export declare function joinSession(body: JoinRequest): Promise<JoinResponse>;
export declare function recoverParticipant(body: RecoverRequest): Promise<RecoverResponse>;
export declare function getPlayerSnapshot(): Promise<PlayerSnapshot>;
export declare function setReady(body: ReadyRequest): Promise<ParticipantCommandResponse>;
export declare function sendHeartbeat(): Promise<HeartbeatResponse>;
export declare function completeStage(body: StageCompleteRequest): Promise<ParticipantCommandResponse>;

// ---- modelService.ts (feature/13-player-app) -------------------------------------------------
export declare function getModel(modelId?: string): Promise<ModelDto>;
export declare function listModelVersions(): Promise<ModelHistoryResponse>;
export declare function changeArchitecture(body: ArchitectureRequest): Promise<ModelCommandResponse>;
export declare function patchWeights(body: WeightsPatchRequest): Promise<ModelCommandResponse>;
export declare function rollbackModel(body: RollbackRequest): Promise<ModelCommandResponse>;
export declare function getModelDiff(params?: { from?: string; to?: string }): Promise<ModelDiffResponse>;
export type TraceQuery =
  | { observation: number[]; modelId?: string }
  | { attemptId: string; stepNo: number };
export declare function getDecisionTrace(query: TraceQuery): Promise<DecisionTraceResponse>;

// ---- trainingService.ts (feature/13-player-app) ----------------------------------------------
export declare function startTraining(body: TrainRequest): Promise<TrainResponse>;
export declare function getTrainingJob(jobId: string): Promise<TrainingJobDto>;

// ---- walletService.ts (feature/13-player-app) ------------------------------------------------
export declare function getShopCatalogue(): Promise<ShopCatalogueResponse>;
export declare function purchaseUpgrade(body: PurchaseRequest): Promise<PurchaseResponse>;
export declare function getWalletHistory(): Promise<WalletHistoryResponse>;

// ---- attemptService.ts (feature/13-player-app) -----------------------------------------------
export declare function startAttempt(body: StartAttemptRequest): Promise<StartAttemptResponse>;
export declare function listAttempts(stage?: 1 | 2): Promise<AttemptListResponse>;
export declare function getAttemptReplay(attemptId: string): Promise<AttemptReplay>;

// ---- authService.ts (feature/14-admin-app) ---------------------------------------------------
export declare function adminLogin(body: AdminLoginRequest): Promise<AdminMeResponse>;
export declare function adminLogout(): Promise<void>;
export declare function getAdminMe(): Promise<AdminMeResponse>;

// ---- worldService.ts (feature/14-admin-app) --------------------------------------------------
export declare function listWorlds(): Promise<WorldListResponse>;

// ---- sessionService.ts (feature/14-admin-app) ------------------------------------------------
export declare function createSession(body: CreateSessionRequest): Promise<CreateSessionResponse>;
export declare function listAdminSessions(): Promise<AdminSessionListResponse>;
export declare function startSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot>;
export declare function pauseSession(sessionId: string, body: PauseSessionRequest): Promise<SessionSnapshot>;
export declare function resumeSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot>;
export declare function unlockStage(sessionId: string, body: UnlockStageRequest): Promise<SessionSnapshot>;
export declare function finishSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot>;
export declare function cancelSession(sessionId: string, body: SessionCommandRequest): Promise<SessionSnapshot>;
export declare function rotateScreenToken(sessionId: string): Promise<ScreenTokenResponse>;
export declare function setPresentation(sessionId: string, body: PresentationCommandRequest): Promise<PresentationDto>;
export declare function getPresentation(sessionId: string): Promise<PresentationDto>;
export declare function getAdminDashboard(sessionId: string): Promise<AdminDashboard>;

// ---- inspectorService.ts (feature/14-admin-app) ----------------------------------------------
export declare function inspectModel(sessionId: string, participantId: string, modelId?: string): Promise<ModelDto>;
export declare function inspectModelVersions(sessionId: string, participantId: string): Promise<ModelHistoryResponse>;
export declare function inspectModelDiff(
  sessionId: string,
  participantId: string,
  params?: { from?: string; to?: string },
): Promise<ModelDiffResponse>;
export declare function inspectDecisionTrace(
  sessionId: string,
  participantId: string,
  query: TraceQuery,
): Promise<DecisionTraceResponse>;
export declare function inspectAttempts(sessionId: string, participantId: string, stage?: 1 | 2): Promise<AttemptListResponse>;
export declare function inspectAttemptReplay(sessionId: string, participantId: string, attemptId: string): Promise<AttemptReplay>;

// ---- screenService.ts (feature/15-screen-app) ------------------------------------------------
export declare function openScreenAccess(sessionId: string, body: ScreenAccessRequest): Promise<ScreenAccessResponse>;
export declare function getScreenSession(sessionId: string): Promise<ScreenSessionResponse>;
export declare function getLeaderboard(sessionId: string): Promise<LeaderboardView>;
```

### f.2 Contexts (`src/context/*.tsx`)

```ts
// ---- ConnectionContext (feature/05-ui-kit) ---------------------------------------------------
export interface ConnectionContextValue {
  status: ConnectionStatus;
  /** True while a REST snapshot is being fetched after a connect or a gap. */
  syncing: boolean;
  /** ISO time of the last successful snapshot. */
  lastSyncAt: string | null;
  /** Fetches the snapshot again and resets the version counters. */
  resync: () => Promise<void>;
  /** Versions of a REST command response, judged like an event: known + 1 raises, higher refetches. */
  noteVersions: (versions: { sessionVersion?: number; stateVersion?: number }) => void;
}

// ---- WorldContext (feature/05-ui-kit) --------------------------------------------------------
export interface WorldContextValue {
  world: WorldViewDto | null;
  /** Level of a stage, or null when the world has no level of that number. */
  level: (stageNo: number) => WorldLevelViewDto | null;
  observationTitle: (key: string) => string;
  actionTitle: (key: string) => string;
}

// ---- PlayerContext (feature/13-player-app) ---------------------------------------------------
export interface LiveAttempt {
  attemptId: string;
  stageNo: number;
  attemptNo: number;
  tickIntervalMs: number;
  /** Steps confirmed by the server so far, in order. */
  steps: AttemptStepDto[];
  /** Last confirmed environment state. */
  state: EnvironmentStateDto;
  /** Set when attempt.finished arrived. */
  result: AttemptDto | null;
}
export interface LiveTraining {
  jobId: string;
  status: TrainingJobStatus;
  requestedEpisodes: number;
  completedEpisodes: number;
  /** One point per progress window, for the reward chart. */
  curve: Array<{ toEpisode: number; meanReward: number; successRate: number }>;
  summary: TrainingSummaryDto;
}
export type PlayerAction =
  | { type: 'snapshot/loaded'; snapshot: PlayerSnapshot }
  | { type: 'session/changed'; session: SessionSnapshot }
  | { type: 'state/patched'; stateVersion: number; patch: Partial<PlayerSnapshot> }
  | { type: 'attempt/step'; data: AttemptStepData }
  | { type: 'attempt/finished'; data: AttemptFinishedData }
  | { type: 'training/progress'; data: TrainingProgressData }
  | { type: 'training/finished'; data: TrainingFinishedData }
  | { type: 'reset' };
export interface PlayerContextValue {
  snapshot: PlayerSnapshot | null;
  liveAttempt: LiveAttempt | null;
  liveTraining: LiveTraining | null;
  loading: boolean;
  error: ApiProblem | null;
  dispatch: (action: PlayerAction) => void;
  refresh: () => Promise<void>;
}

// ---- AdminContext (feature/14-admin-app) -----------------------------------------------------
export type AdminAction =
  | { type: 'me/loaded'; admin: AdminMeResponse | null }
  | { type: 'dashboard/loaded'; dashboard: AdminDashboard }
  | { type: 'session/changed'; session: SessionSnapshot }
  | { type: 'participant/changed'; data: ParticipantStatusData }
  | { type: 'leaderboard/changed'; leaderboard: LeaderboardView }
  | { type: 'reset' };
export interface AdminContextValue {
  admin: AdminMeResponse | null;
  dashboard: AdminDashboard | null;
  loading: boolean;
  error: ApiProblem | null;
  dispatch: (action: AdminAction) => void;
  refresh: () => Promise<void>;
}
/** `AdminProvider` mounts behind the login gate, so it is given the logged-in teacher. */
export interface AdminProviderProps {
  admin: AdminMeResponse;
  children: ReactNode;
}
// ---- AdminScopeContext (feature/14-admin-app), published by AdminProvider beside AdminContext -
export type AdminSignal =
  | { kind: 'event'; event: NeuroRobotEvent }      // an applied event, after the reducer
  | { kind: 'stepGap'; attemptId: string }         // a step was missed: refetch that replay
  | { kind: 'loaded' };                            // a full dashboard load finished
export interface AdminScopeValue {
  sessions: UseAdminSessionsResult;
  sessionId: string | null;
  /** Last create or rotate answer; memory only. */
  screenLink: ScreenTokenResponse | null;
  setScreenLink: (link: ScreenTokenResponse | null) => void;
  /** Registers a listener of signals; returns the function that removes it. */
  subscribe: (listener: (signal: AdminSignal) => void) => () => void;
}

// ---- ScreenContext (feature/15-screen-app) ---------------------------------------------------
export interface ScreenContextValue {
  screen: ScreenSessionResponse | null;
  leaderboard: LeaderboardView | null;
  /** False until the screen token was exchanged for the cookie. */
  authorised: boolean;
  error: ApiProblem | null;
}
```

### f.3 Hooks (`src/hooks/*.ts`)

A hook owns request state (`loading`, `error`) and returns plain values and callbacks; components
only render them. Every command hook builds its request with `newCommandId()` and the current
`snapshot.version`, keeps the same `commandId` for automatic retries after a network error, and on
`STATE_VERSION_CONFLICT` refreshes the snapshot instead of retrying blindly.

| Hook | Owner | Returns |
|---|---|---|
| `useRealtime(role, destinations, onEvent)` | 05 | `{ status: ConnectionStatus }`; connects, subscribes, cleans up |
| `useSnapshotSync(options)` | 05 | `{ syncing: boolean, resync(): Promise<void>, accept(event: NeuroRobotEvent): 'apply' \| 'ignore' \| 'gap', noteVersions(versions: { sessionVersion?: number; stateVersion?: number }): void }`; the gap rule of `events.md` section 5 with buffering during a fetch |
| `useConnectionStatus()` | 05 | `ConnectionContextValue` |
| `useWorld()` | 05 | `WorldContextValue` |
| `useNetworkLayout(architecture, size)` | 05 | `{ nodes: Array<{ layer, index, x, y, label }>, edges: Array<{ layer, from, to, x1, y1, x2, y2 }> }` for `NetworkGraph` |
| `useGridScene(scene)` | 05 | `GridScene \| null` (validated shape of `robotics-world-v1.md`) |
| `useReplayPlayer(steps, tickIntervalMs)` | 05 | `{ index: number, playing: boolean, play(), pause(), seek(index: number) }` |
| `useReducedMotion()` | 05 | `boolean` |
| `usePlayerSnapshot()` | 13 | `PlayerContextValue`; the provider logic: initial fetch, realtime subscription, reducer |
| `usePlayerScreen()` | 13 | `'lobby' \| 'architect' \| 'trainer' \| 'waiting' \| 'final'` plus `paused: boolean`, derived from the snapshot |
| `usePlayerPermissions()` | 13 | `PlayerPermissionsDto` (or all denied while loading) |
| `useJoinSession(code)` | 13 | `{ lookup: SessionLookupResponse \| null, join(form: { alias, robotName, avatar }): Promise<JoinResponse>, joining: boolean, error: ApiProblem \| null }` |
| `useRecover()` | 13 | `{ recover(sessionCode: string, recoveryCode: string): Promise<void>, recovering: boolean, error }` |
| `useReady()` | 13 | `{ ready: boolean, setReady(ready: boolean): Promise<void>, pending: boolean }` |
| `useStageComplete()` | 13 | `{ complete(): Promise<void>, pending: boolean }` |
| `useHeartbeat()` | 13 | `void`; sends the heartbeat every 15 s and reports version drift to `useSnapshotSync` |
| `useArchitectureEditor()` | 13 | `{ options: ArchitectureOptionDto[], current: number[], apply(hiddenLayerSizes: number[]): Promise<void>, pending, error }` |
| `useWeightEditor()` | 13 | `{ model: ModelDto \| null, draft: Map<string, number>, select(edge), selected, setValue(value: number), commit(): Promise<void>, discard(), dirty: boolean, pending, error }` |
| `useModelHistory()` | 13 | `{ versions: ModelVersionSummaryDto[], rollback(modelId: string): Promise<void>, loading, pending }` |
| `useModelDiff(from?, to?)` | 13 | `{ diff: ModelDiffResponse \| null, loading, error }` |
| `useDecisionTrace(query)` | 13 | `{ trace: DecisionTraceResponse \| null, loading, error }` |
| `useTraining()` | 13 | `{ packs: ShopItemDto[], strategies: StrategyViewDto[], start(packKey: string, strategy: TrainingStrategy): Promise<void>, live: LiveTraining \| null, last: TrainingJobDto \| null, pending, error }` |
| `useShop()` | 13 | `{ items: ShopItemDto[], balance: number, buy(upgradeKey: string): Promise<void>, loading, pending, error }` |
| `useWalletHistory()` | 13 | `{ history: WalletHistoryResponse \| null, loading }` |
| `useAttemptRun()` | 13 | `{ start(): Promise<void>, live: LiveAttempt \| null, attemptsLeft: number, pending, error }` |
| `useAttemptHistory(stage?)` | 13 | `{ attempts: AttemptDto[], loading }` |
| `useAttemptReplay(attemptId)` | 13 | `{ replay: AttemptReplay \| null, loading, error }` |
| `useAdminAuth()` | 14 | `{ admin: AdminMeResponse \| null, login(username, password): Promise<void>, logout(): Promise<void>, checking: boolean, error }` |
| `useWorlds()` | 14 | `{ worlds: WorldSummaryDto[], loading, failed: boolean }` |
| `useAdminSessions()` | 14 | `{ sessions: AdminSessionSummaryDto[], live: AdminSessionSummaryDto \| null, create(worldKey, worldVersion): Promise<CreateSessionResponse>, loading, pending, error }` |
| `useDashboard(sessionId \| null, admin?)` | 14 | `AdminContextValue` plus the sync options of the connection and `subscribe`; the provider logic: fetch, realtime subscription, reducer; `useAdminScope()` reads `AdminScopeValue` |
| `useSessionControl(sessionId)` | 14 | `{ start(), pause(message?: string), resume(), unlock(), finish(), cancel(), rotateScreen(): Promise<ScreenTokenResponse>, pending: boolean, error }` |
| `useLessonTimer()` | 14 | `{ elapsedMs: number, remainingMs: number, paused: boolean }`, ticking locally from `SessionTimerDto` |
| `useParticipantInspector(sessionId, participantId)` | 14 | `{ model: ModelDto \| null, versions: ModelVersionSummaryDto[], attempts: AttemptDto[], replay: AttemptReplay \| null, openReplay(attemptId), liveSteps: AttemptStepDto[], loading, error }` |
| `useScreenAccess(sessionId)` | 15 | `{ authorised: boolean, error: ApiProblem \| null }`; reads `#token=` once, exchanges it, removes it from the address bar |
| `useScreenBoard(sessionId)` | 15 | `ScreenContextValue`; fetch, realtime subscription, leaderboard gap rule |
| `useGuideRemote(index, onIndexChange)` | 24 | `{ view: GuideRemoteView }` |

### f.4 Routes and page components

| Route | Page component | Owner | Shows |
|---|---|---|---|
| `/` | redirect to `/player/join` | S1 | |
| `/player/join` (`?code=`) | `JoinPage` | 13 | `JoinForm`, `RobotCustomizer`, warning not to enter a real name, recovery code after joining |
| `/player/recover` | `RecoverPage` | 13 | session code and recovery code form |
| `/player/play` | `PlayPage` | 13 | one shell that renders by `usePlayerScreen()`: `LobbyView`, `ArchitectView`, `TrainerView`, `WaitingView`, `FinalView`; `PausedOverlay` on top while paused; tabs Map / Brain / History |
| `/player/history` | `HistoryPage` | 13 | own attempts of every stage |
| `/player/history/:attemptId` | `ReplayPage` | 13 | `AttemptReplayViewer` with the model revision and "show the math" |
| `/admin/login` | `AdminLoginPage` | 14 | login form |
| `/admin` | `AdminHomePage` | 14 | without a live session: `CreateSessionForm`; with one: `SessionControls`, `LessonTimer`, `ParticipantTable`, `AnalyticsPanel`, QR and screen link |
| `/admin/participants/:participantId` | `InspectorPage` | 14 | read-only model, weights, before and after, attempts and replay of one participant |
| `/admin/leaderboard` | `AdminLeaderboardPage` | 14 | the three tables, preliminary or final |
| `/screen/:sessionId` (`#token=`) | `ScreenPage` | 15 | by session state: `ScreenLobby` (QR, code, head count), `ScreenBoard` (three tables), paused banner, `ScreenFinal` (winners); `ScreenDeck` in place of all of them while a presentation is on and the session is LOBBY or ACTIVE |
| `/guide` | `PupilGuidePage` | 22 | |
| `/guide/lesson` | `LessonGuidePage` | 23 | |
| `/admin/guide` | `AdminGuidePage` | 23 | |
| `*` | `NotFoundPage` | S1 | |

`/player/*` except join and recover redirects to `/player/join` when the snapshot request answers
401; `/admin/*` except login redirects to `/admin/login` on 401.

Shared presentational components of `feature/05-ui-kit` (`src/components/`): `NetworkGraph` (SVG:
layers, edges with sign colour, thickness and number, selection, trace pulses), `GameMap` (SVG grid,
robot, hazards, bonuses, path), `WeightEditor` (bottom sheet with slider and contribution),
`RobotAvatar`, `LeaderboardTable`, `QrCode`, `RewardChart`, `ReplayControls`, `ConnectionBanner`,
`AppShell`, `BottomSheet`, `TabBar`, `PrimaryButton`, `ScoreBadge`. Feature-specific components live
under `src/components/player/` (13), `src/components/admin/` (14), `src/components/screen/` (15).

---

## (g) Decisions taken where the specification was open or silent

| # | Decision | Reason |
|---|---|---|
| 1 | `ParticipantStatus` has five life-cycle values; `DISCONNECTED` of the draft is replaced by the flag `connected` (`ParticipantDto.online`) | a disconnect must not erase whether the participant was READY, PLAYING or WAITING |
| 2 | Exactly one `session.*` event per session command; `session.updated` covers start and unlock | one event per version makes the gap rule exact |
| 3 | No model parameters on the socket, not even to their owner | one rule that is easy to test; parameters are read by REST |
| 4 | Scored runs are paced by the server (`tickIntervalMs`), each tick persisted | pause, reconnect and restart then need no special case (specification 16.3) |
| 5 | A scored run ends as FAILURE with reason `LOOP` when the full state repeats | a frozen greedy model in a deterministic world would repeat forever; the participant gets the result at once |
| 6 | Mistakes are stored in three counters (collisions, dangerous decisions, other) | the proposed quality formula needs them separately |
| 7 | All weights and biases are always within -1..1, by hand and by training (`parameterClip`) | one range for the editor, the colours and the validator |
| 8 | One unfinished training job per participant; model edits and attempts wait for it | a trained result must have one unambiguous parent |
| 9 | Training packs are sold through `POST /player/train`, sensors through `POST /player/upgrades`; both are rows of `purchases` | the two routes of section 21 keep their meaning; one place counts limits |
| 10 | Rollback is free and creates a new version | specification 11.2 recommends a free safety function; history stays linear |
| 11 | A participant may declare a stage done (`completeStage`); it is not reversible | specification 4.2; a simple rule for the teacher's "who is waiting" view |
| 12 | Late joining is allowed while the session is ACTIVE | a pupil who arrives late or lost both cookie and code must be able to take part |
| 13 | `cancelSession`, `listAdminSessions`, `rotateScreenToken`, `GET /screen/{id}/session` were added | without them a teacher is stuck after a reload or an abandoned lobby |
| 14 | Finishing is allowed from stage 1 | the 30-minute limit is hard; the teacher must be able to end early |
| 15 | Join and recovery codes use the alphabet `A-H J-N P-Z 2-9` | no 0/O and 1/I confusion on a projector |
| 16 | The projector demonstration of a pupil's model is the teacher's inspector page shown on the projector; the `/screen` role has no demo mode in V1 | keeps the screen role strictly public and read-only |
| 17 | CTA click tracking, the final survey and avatar changes after joining are not part of V1 | plan section 11 |
| 18 | The lesson presentation has its own version (`presentation_version`) and event and is not a session command | a slide change must not make every pupil's client refetch its snapshot, nor write a control row |
