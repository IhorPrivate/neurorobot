import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests of NeuroRobot. They run against a stack that is already up: the compose stack
 * (infra/compose) locally and in CI, or the Vite dev server for the page tests (`--grep @page`).
 * There is no `webServer` entry on purpose.
 *
 * Tags: `@page` needs only the SPA; `@stack` needs the backend behind the same origin; `@multi`
 * opens its own contexts for several roles (fixtures/roles.ts) and therefore runs in one project.
 * The acceptance cases under `tests/acceptance` carry `@stack @acceptance @p<NN>` (`@load` for the
 * load cases) and run in the serial project `acceptance` only: the stack allows one live session per
 * teacher account, so two cases that create a session must never run at the same time.
 */
const baseURL = process.env.E2E_BASE_URL ?? 'http://localhost:8088';
const ci = Boolean(process.env.CI);
/** `E2E_RETRIES` when set (the CI sets it to 0 on sabotage runs; an empty value counts as unset), else 1 in CI and 0 locally. */
const retries = process.env.E2E_RETRIES ? Number(process.env.E2E_RETRIES) : ci ? 1 : 0;

export default defineConfig({
  testDir: 'tests',
  outputDir: 'test-results',
  fullyParallel: true,
  forbidOnly: ci,
  // In CI the whole run ends by itself before the stack job's 40 minutes (build, start and install take up to about 12), so a hung
  // stack still leaves the report upload and the container logs; no maxFailures: a sabotage run wants the full list of failures.
  ...(ci ? { globalTimeout: 25 * 60_000 } : {}),
  retries,
  workers: ci ? 2 : undefined,
  reporter: [['html', { open: 'never', outputFolder: 'playwright-report' }], ['list']],
  use: {
    baseURL,
    trace: 'on-first-retry',
    screenshot: 'only-on-failure',
    video: 'retain-on-failure',
  },
  projects: [
    // A pupil's phone held upright. API-only and multi-role tests are not repeated here.
    {
      name: 'mobile-portrait',
      use: { ...devices['Pixel 7'] },
      testIgnore: '**/acceptance/**',
      grepInvert: /@stack|@multi/,
    },
    // The teacher's laptop and the projector.
    { name: 'desktop', use: { ...devices['Desktop Chrome'] }, testIgnore: '**/acceptance/**' },
    // The acceptance cases of feature 16: one worker, in file order; each case picks the device of each role itself.
    {
      name: 'acceptance',
      testMatch: 'acceptance/**/*.spec.ts',
      use: { ...devices['Desktop Chrome'] },
      workers: 1,
      fullyParallel: false,
      timeout: 120_000,
    },
  ],
});
