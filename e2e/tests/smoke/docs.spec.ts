import { expect, test } from '@playwright/test';

// Served only when the backend runs with NEUROROBOT_DOCS_ENABLED=true, as the local and the CI
// stack do (infra/compose/env/backend.env.example). Skip with `--grep-invert @docs` elsewhere.
test.describe('API documentation through the proxy', { tag: ['@stack', '@docs'] }, () => {
  test('GET /v3/api-docs returns the OpenAPI document', async ({ request }) => {
    const response = await request.get('/v3/api-docs');

    expect(response.status()).toBe(200);
    const document = (await response.json()) as { openapi: string; info: { title: string }; paths: Record<string, unknown> };
    expect(document.openapi).toMatch(/^3\./);
    expect(document.info.title).toBe('NeuroRobot API');
    expect(Object.keys(document.paths)).toContain('/csrf');
  });

  test('Swagger UI opens and loads the document', async ({ page }) => {
    await page.goto('/swagger-ui.html');

    await expect(page).toHaveTitle('Swagger UI');
    // the title of the document: shown only after the UI fetched its configuration and /v3/api-docs
    // springdoc builds the document on its first request, which takes several seconds on a loaded runner
    await expect(page.getByText('NeuroRobot API').first()).toBeVisible({ timeout: 20_000 });
  });
});
