import { defineConfig, devices } from '@playwright/test';

/**
 * End-to-end tests of NeuroRobot. They run against a stack that is already up: the compose stack
 * (infra/compose) locally and in CI, or the Vite dev server for the page tests (`--grep @page`).
 * There is no `webServer` entry on purpose.
 *
 * Tags: `@page` needs only the SPA; `@stack` needs the backend behind the same origin; `@multi`
 * opens its own contexts for several roles (fixtures/roles.ts) and therefore runs in one project.
 */
const baseURL = process.env.E2E_BASE_URL ?? 'http://localhost:8088';
const ci = Boolean(process.env.CI);

export default defineConfig({
  testDir: 'tests',
  outputDir: 'test-results',
  fullyParallel: true,
  forbidOnly: ci,
  retries: ci ? 2 : 0,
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
    { name: 'mobile-portrait', use: { ...devices['Pixel 7'] }, grepInvert: /@stack|@multi/ },
    // The teacher's laptop and the projector.
    { name: 'desktop', use: { ...devices['Desktop Chrome'] } },
  ],
});
