# NeuroRobot

An educational multiplayer web application for one lesson. Pupils join a session from their phones,
build a small neural network that drives a robot (stage "Architect"), train it (stage "Trainer") and
send it on scored runs; the teacher creates and steers the session; a projector shows the join code
and the live rating.

- **Backend**: Java 25, Spring Boot 4.1, Maven, PostgreSQL 18, Flyway. One modular monolith; stateless
  REST for commands and snapshots, STOMP over WebSocket for announcements.
- **Frontend**: React, TypeScript, Vite, SCSS, Yarn 4. One SPA with the entry routes `/player`,
  `/admin` and `/screen`.
- **End-to-end tests**: a separate Playwright project.
- **Delivery**: three container images (postgres, backend, frontend with nginx), one compose stack,
  GitHub Actions.

## Layout

```
backend/                  Maven project; src/main, src/test (unit, slice), src/integrationTest (*IT, Testcontainers)
frontend/                 Vite project; src/{components,hooks,services,context,pages,routes,...}
e2e/                      Playwright project: fixtures/, pages/, tests/
infra/docker/<image>/     Dockerfile and its allow-list Dockerfile.dockerignore; frontend/nginx/ the web server
infra/compose/            docker-compose.yml and env/*.env.example (one file per container)
infra/terraform/          AWS (bootstrap and env stacks)
docs/architecture.md      modules, layers, ports, state machines (frozen contract)
docs/contracts/           openapi.yaml, events.md, robotics-world-v1.md (frozen contracts)
tools/coverage_gate.py    per-feature coverage gate used by CI
.github/workflows/ci.yml  jobs: changes, backend, frontend, stack
```

## Run it locally

Needs Docker with Compose v2 and BuildKit. Everything is built inside the images; no JDK or Node on the host.

```bash
# 1. one env file per container, from the committed examples (the copies are git-ignored)
cd infra/compose
for f in env/*.env.example; do cp "$f" "${f%.example}"; done
#    then change the passwords in env/postgres.env and env/backend.env (the database password in both)

# 2. build the three images and start; returns when every health check is green
docker compose up -d --build --wait

# 3. open the application
#    http://localhost:8088/player/join   pupils
#    http://localhost:8088/admin         teacher
#    http://localhost:8088/screen/<id>   projector (link shown to the teacher)
```

`docker compose logs -f backend` follows a container; `docker compose down` stops the stack and
keeps the database; `docker compose down -v` also deletes the database volume.
A database volume written before pull request #24 must be dropped with `docker compose down -v`:
the backend refuses to start on it, because the stored world manifest fingerprint no longer matches
("manifest changed under an unchanged version").

To keep the real env files outside the repository, put `postgres.env`, `backend.env` and
`frontend.env` in one directory and name it with an absolute path:
`ENV_DIR=/path/to/Instructions/env docker compose up -d --build --wait`.

Only the frontend container publishes a port (8088). nginx serves the SPA and proxies `/api`, `/ws`
and the API documentation to the backend; the backend and the database are reachable only inside
the compose network. For a classroom, set `NEUROROBOT_PUBLIC_BASE_URL` in `backend.env` to the
address the pupils' phones use (for example `http://192.168.1.10:8088`): it is the base of the join
links and the only accepted WebSocket origin. Such an address is not localhost, so the backend then
refuses the example admin password and recovery pepper: replace both in `backend.env`.

Known limits of a classroom stack:
- Rate limits count per client address, not per class: two classes behind one school address share
  the 40 joins a minute (see Configuration).
- Anyone who knows the session code can fill all places in one burst, and there is no route to
  remove a participant.
- A projector tab in the teacher's own browser is served by the teacher's cookie, so a bare link
  (without the token), or a tab that was open before the teacher rotated the link, still shows the
  board there (refreshed every 30 seconds, no live updates). A rotated link that is opened again is
  refused in every browser: open the projector from the link of the teacher's panel. On a network
  without WebSocket the board refreshes every 30 seconds.
- Outside a closed LAN, serve the stack over HTTPS with secure cookies (`NEUROROBOT_COOKIE_SECURE=true`)
  and its own host name.

### Without containers (development)

```bash
# backend: needs JDK 25 and a PostgreSQL 18 on localhost:5432 (database, user and password "neurorobot")
cd backend && mvn spring-boot:run          # http://localhost:8080

# frontend: needs Node 24 (or 22) with corepack; the dev server proxies /api and /ws to localhost:8080
cd frontend && corepack enable && yarn install && yarn dev     # http://localhost:5173
```

## API documentation (Swagger UI)

The backend serves the OpenAPI document and Swagger UI when `NEUROROBOT_DOCS_ENABLED=true`, as the
env example sets it for the local and the CI stack (keep it off in production):

- Swagger UI: <http://localhost:8088/swagger-ui.html> (stack) or <http://localhost:8080/swagger-ui.html> (backend alone)
- OpenAPI document: `/v3/api-docs` (JSON) and `/v3/api-docs.yaml`

The contract the code is tested against is `docs/contracts/openapi.yaml`; realtime events are in
`docs/contracts/events.md`.

## Tests

| Tier | Where | Command | What runs |
|---|---|---|---|
| Backend | `backend/` | `mvn -B -ntp verify` | unit and slice tests (surefire), `*IT` integration tests with a PostgreSQL 18 container (failsafe, Testcontainers; needs Docker), JaCoCo report in `target/site/jacoco` |
| Frontend | `frontend/` | `yarn lint && yarn typecheck && yarn test:coverage` | ESLint, TypeScript, Vitest with Testing Library, coverage in `coverage/` |
| End-to-end | `e2e/` | `yarn test` | Playwright on Chromium, projects `mobile-portrait` and `desktop`, against a running stack |

`yarn test` in `frontend/` runs Vitest once without coverage; `yarn test:watch` watches.

Coverage gate: every class or file a feature lists in `backend/coverage-gates/*.gate` or
`frontend/coverage-gates/*.gate` must reach 90 % of lines and of branches. CI runs
`tools/coverage_gate.py` after the tests of each tier; its header explains the file format.

### End-to-end tests

```bash
cd e2e
corepack enable && yarn install
yarn install:browsers        # once: Chromium and its system libraries
yarn test                    # all tests against http://localhost:8088 (the compose stack)
yarn ui                      # Playwright UI mode: pick tests, watch them, inspect traces
yarn report                  # open the HTML report of the last run
```

- Another address: `E2E_BASE_URL=http://host:port yarn test`.
- Tags: `@page` needs only the SPA, `@stack` needs the backend behind the same origin, `@docs` needs
  the API documentation switched on, `@multi` drives several roles at once.
  The page tests also run against the Vite dev server:
  `E2E_BASE_URL=http://localhost:5173 yarn test --grep @page`.
- `fixtures/roles.ts` gives a test one browser context per role (teacher, pupils, projector);
  `fixtures/api.ts` arranges sessions through REST; `pages/` holds page objects.
- A failed test keeps its screenshot, video and trace. All of it is
  in the HTML report, which CI uploads as the artifact `playwright-report`.

**The acceptance project.** The cases of the 18 acceptance points (`e2e/tests/acceptance/`) run in the
Playwright project `acceptance` only: one worker, files in order, 120 s a case. The stack allows one live
session per teacher account, so two cases that create a session must never run at the same time; every
case first cancels a live session an earlier crash left. The phone and desktop projects ignore the folder.

```bash
yarn test:acceptance         # the acceptance project only (needs the stack and the limits below)
yarn test:page               # the @page cases (no backend needed)
yarn test --project=acceptance --grep @p37    # one acceptance point; @handover, @load work the same way
yarn lint                    # ESLint with eslint-plugin-playwright (no waitForTimeout, test.only, skips, force)
```

- Tags of an acceptance case: `@stack @acceptance` and `@p31` to `@p48` (the point), or `@handover` for a
  case handed over by another feature; `@load` for the cases with 30 pupils. Titles start with the row id (`A37-1 ...`).
- **Limits.** Every request of the suite comes from one address, so the per-address limits (login 5,
  join 40, recover 40, lookup 90 a minute) fit one class but not the whole suite, and the per-principal limit
  (120 a minute) fits one teacher but not every case logged in as the shared one. `e2e/stack.env` raises those five
  (L2 still holds the teacher page to 120 a minute); CI appends it to `backend.env`. For a local stack do the same before `docker compose up`:
  `cat e2e/stack.env >> infra/compose/env/backend.env` (the defaults in `application.yaml` stay).
- **Retries.** None, in CI and locally: a flaky case fails the run. `E2E_RETRIES=n` sets them for a manual run.
- **When CI runs it.** On pushes to `develop` and `main` (and `sabotage/16-*` gate rounds), on pull
  requests into `main` and on pull requests that change `e2e/**`, `infra/**` or `.github/workflows/ci.yml`.
  Every other pull request runs the smoke and fit specs only (`--project=mobile-portrait --project=desktop`).
  To run the acceptance project by hand against a stack: start it as above, then
  `E2E_BASE_URL=http://localhost:8088 yarn test:acceptance` in `e2e/`.

## Continuous integration

`.github/workflows/ci.yml` runs on every pull request into `develop` or `main` and on pushes to them.
A job runs only when its part of the tree changed:

- `backend`: `mvn -B -ntp verify`, then the coverage gate.
- `frontend`: lint, type check, tests with coverage, the coverage gate, production build.
- `stack`: after the two above succeeded or were skipped, when `backend/`, `frontend/`,
  `infra/docker/`, `infra/compose/`, `e2e/` or the workflow changed. It builds the three images from
  the compose file (layers cached in the GitHub Actions cache), starts the stack from the
  `*.env.example` files, waits for the health checks and runs the Playwright project against it.
  `yarn lint` and `yarn typecheck` of `e2e/` run first; the acceptance project runs only under the
  conditions above (output `acceptance` of the job `changes`).

## Configuration

Configuration comes from environment variables only; each container reads its own env file and
nothing else.

| Container | File (example in `infra/compose/env/`) | Variables |
|---|---|---|
| postgres | `postgres.env` | `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` (read when the volume is first initialised) |
| backend | `backend.env` | `SPRING_DATASOURCE_URL`, `_USERNAME`, `_PASSWORD`; `NEUROROBOT_PUBLIC_BASE_URL`; `NEUROROBOT_COOKIE_SECURE` (`false` only over plain HTTP); `NEUROROBOT_DOCS_ENABLED`; `NEUROROBOT_AUTH_ADMIN_USERNAME`, `NEUROROBOT_AUTH_ADMIN_PASSWORD`, `NEUROROBOT_AUTH_RECOVERYPEPPER` |
| frontend | `frontend.env` | `BACKEND_ORIGIN` (where nginx proxies), `NGINX_RESOLVER` (DNS server nginx asks) |

Every other backend setting and its default (limits, rate limits, purge) is listed in
`backend/src/main/resources/application.yaml`. The rate limits of the public routes are keyed by the client
address, which a whole class behind one school address shares: join 40 and recover 40 a minute (a full
session at once), session lookup by code 90, admin login 5 (`NEUROROBOT_RATE_JOIN`, `NEUROROBOT_RATE_RECOVER`,
`NEUROROBOT_RATE_LOOKUP`, `NEUROROBOT_RATE_LOGIN`). The admin password and recovery pepper of
`backend.env.example` are refused at start-up unless `NEUROROBOT_PUBLIC_BASE_URL` is a localhost address.
A module adds its own `NEUROROBOT_<MODULE>_<KEY>` variables without editing that file. Real env files are never committed: `*.env` is git-ignored and
only `*.env.example` is tracked. Ports, users, health checks and start commands are part of the
images (`infra/docker/<image>/Dockerfile`), so compose and AWS ECS run the same images the same way.

Base images are pinned by tag and digest in the Dockerfiles; refresh the digests in a pull request
of their own.

## License

See `LICENSE`.
