import { readdirSync, readFileSync, statSync } from 'node:fs';
import { join, relative, resolve, sep } from 'node:path';

import { describe, expect, it } from 'vitest';

/** The repository root: this file is `frontend/src/constants/noRussian.test.ts`. */
const ROOT = resolve(import.meta.dirname, '../../..');
const SKIPPED_DIRECTORIES = new Set(['node_modules', '.yarn', 'test-results', 'playwright-report', 'blob-report']);
/** The eight letters that Ukrainian never uses (Russian yery, e oborotnoe, hard sign, yo; both cases), written as escapes so that this file does not contain them. */
const RUSSIAN_ONLY = /[\u044B\u044D\u044A\u0451\u042B\u042D\u042A\u0401]/u;

/** Every file under `path` (a file or a directory) that is not inside a skipped directory, as a repository-relative path. */
function filesUnder(path: string): string[] {
  const stat = statSync(path, { throwIfNoEntry: false });
  if (stat === undefined) return [];
  if (stat.isFile()) return [relative(ROOT, path)];
  return readdirSync(path, { withFileTypes: true }).flatMap((entry) =>
    entry.isDirectory() && SKIPPED_DIRECTORIES.has(entry.name) ? [] : filesUnder(join(path, entry.name)),
  );
}

/** The files the guard scans: `frontend/src`, `frontend/index.html`, `e2e/`. */
function scannedFiles(roots: readonly string[] = ['frontend/src', 'frontend/index.html', 'e2e']): string[] {
  return roots.flatMap((root) => filesUnder(resolve(ROOT, root)));
}

describe('no Russian', () => {
  // Red when a Russian-only letter appears in any scanned file (for example a Russian `yo` in a comment of `e2e/pages/JoinPage.ts`).
  it('G01 no file under frontend/src, frontend/index.html or e2e holds a letter that Ukrainian never uses', () => {
    const found: string[] = [];
    for (const file of scannedFiles()) {
      const bytes = readFileSync(resolve(ROOT, file));
      if (bytes.includes(0)) continue;
      bytes.toString('utf8').split('\n').forEach((line, index) => {
        if (RUSSIAN_ONLY.test(line)) found.push(`${file}:${String(index + 1)}`);
      });
    }

    expect(found, `Russian-only letters at:\n${found.join('\n')}`).toEqual([]);
  });

  // Red when the scan root is wrong (`../e2e2`): the guard would pass while scanning nothing.
  it('G02 the scanned list holds index.html, e2e/pages/JoinPage.ts and this folder, no node_modules, and more than 400 files', () => {
    const files = scannedFiles();
    const own = join('frontend', 'src', 'constants', 'noRussian.test.ts');

    expect(files).toContain('frontend/index.html');
    expect(files).toContain(join('e2e', 'pages', 'JoinPage.ts'));
    expect(files).toContain(own);
    expect(files.filter((file) => file.split(sep).includes('node_modules'))).toEqual([]);
    expect(files.length).toBeGreaterThan(400);
  });
});
