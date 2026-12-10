// @vitest-environment node
import { execFile } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { promisify } from 'node:util';

import { describe, expect, it } from 'vitest';

const run = promisify(execFile);
const frontendRoot = fileURLToPath(new URL('../..', import.meta.url));

describe('generated API types', () => {
  // Regenerates the types from docs/contracts/openapi.yaml in memory and compares them with the
  // committed files. Red means: the contract changed, run `yarn gen:api` and commit the result.
  it('match the OpenAPI contract (src/types/api.d.ts and src/types/index.ts are not stale)', async () => {
    const { stdout } = await run(process.execPath, ['scripts/gen-api.mjs', '--check'], { cwd: frontendRoot });

    expect(stdout).toContain('API types are up to date');
  }, 60_000);
});
