# NeuroRobot

Educational multiplayer web application: pupils build and train a small neural network that drives
a robot; a teacher runs the session; a projector shows the rating.

Instructions: ../Instructions

- `../Instructions` holds every side and configuration file of the project, outside this repository:
  plans under `../Instructions/plans` (the abstract plan, one folder per feature, briefs, reports),
  the specification under `../Instructions/spec`, real env files under `../Instructions/env`.
- The harness is the Claude Code plugin at `../Instructions/harness`. Start a session with
  `../Instructions/harness/bin/claude-harness` from this directory; `HARNESS.md` there is the procedure.
- Personal rules in `~/.claude` apply and win where they differ from a skill of the harness.

## Layout

- `backend/` Java 25, Spring Boot 4.1, Maven: one modular monolith, package `ua.nure.neurorobot.<module>`.
- `frontend/` React, TypeScript, Vite, SCSS, Yarn 4: one SPA with the trees `/player`, `/admin`, `/screen`.
- `e2e/` separate Playwright project (own `package.json` and lockfile), run against the compose stack.
- `infra/docker/{backend,frontend,postgres}/` Dockerfiles; `infra/compose/` the stack and `env/*.env.example`;
  `infra/terraform/` AWS.
- `docs/` the frozen contracts; `tools/coverage_gate.py` the per-feature coverage gate;
  `.github/workflows/ci.yml` jobs `changes`, `backend`, `frontend`, `stack`.

## Frozen contracts

`docs/architecture.md`, `docs/contracts/openapi.yaml`, `docs/contracts/events.md`,
`docs/contracts/robotics-world-v1.md` and `backend/src/main/resources/db/migration/V1__init.sql`
change only with the orchestrator's approval. If one is wrong for your task, report the smallest
correction and work around it. Where a plan and the code on `develop` disagree, the code wins.

## Commands

- Backend (in `backend/`): `mvn -B -ntp verify` (unit, integration with Testcontainers, JaCoCo report).
- Frontend (in `frontend/`): `yarn lint`, `yarn typecheck`, `yarn test:coverage`, `yarn build`.
- End-to-end (in `e2e/`): `yarn test` against `E2E_BASE_URL` (default `http://localhost:8088`).
- Stack: `docker compose -f infra/compose/docker-compose.yml up -d --build --wait`.
- Coverage gate: `python3 tools/coverage_gate.py` (see its header); features add `<tier>/coverage-gates/<feature>.gate`.

Details of each are in `README.md`.
