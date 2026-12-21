import { readdirSync, readFileSync } from 'node:fs';
import { dirname, join, relative, resolve, sep } from 'node:path';

import { describe, expect, it } from 'vitest';

const SRC = resolve(import.meta.dirname, '..');

/** Every source file under `src` (tests, styles and the test helpers are not sources), as a path relative to `src` with `/`. */
function sourceFiles(directory = SRC): string[] {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const path = join(directory, entry.name);
    if (entry.isDirectory()) return entry.name === 'test' ? [] : sourceFiles(path);
    return /\.tsx?$/.test(entry.name) && !entry.name.includes('.test.') ? [relative(SRC, path).split(sep).join('/')] : [];
  });
}

/** The modules a file imports, resolved to a path under `src` without the extension: `from '...'`, `import '...'` and `import('...')`. */
function importsOf(file: string): string[] {
  const text = readFileSync(join(SRC, file), 'utf8');
  return [...text.matchAll(/(?:from|import)\s*\(?\s*['"]([^'"]+)['"]/g)].map((match) => {
    const specifier = match[1] ?? '';
    if (specifier.startsWith('@/')) return specifier.slice(2);
    if (specifier.startsWith('.')) return relative(SRC, resolve(SRC, dirname(file), specifier)).split(sep).join('/');
    return specifier;
  });
}

/** The files that import `module` (a path under `src` without the extension). */
function importersOf(module: string, files: readonly string[]): string[] {
  return files.filter((file) => importsOf(file).includes(module)).sort();
}

/** The notes and the lecturer's code, by module, with the only files that may import each. */
const LECTURER_ONLY: ReadonlyArray<readonly [string, readonly string[]]> = [
  // the selector and the two dictionaries; the English dictionary imports the type of the Ukrainian one
  ['constants/guideNotesTexts', ['components/admin/LecturerGuide.tsx', 'hooks/useGuideTimer.ts', 'hooks/useLecturerGuide.ts']],
  ['constants/texts/uk/guideNotesTexts', ['constants/guideNotesTexts.ts', 'constants/texts/en/guideNotesTexts.ts']],
  ['constants/texts/en/guideNotesTexts', ['constants/guideNotesTexts.ts']],
  ['hooks/useLecturerGuide', ['components/admin/LecturerGuide.tsx', 'pages/admin/AdminGuidePage.tsx']],
  ['components/admin/LecturerGuide', ['pages/admin/AdminGuidePage.tsx']],
  ['hooks/useGuideTimer', ['hooks/useLecturerGuide.ts']],
  ['pages/admin/AdminGuidePage', ['routes/AdminRoutes.tsx']],
];

describe('the notes stay in the admin chunk', () => {
  // Red when `LessonDeck.tsx` (or any other file) imports the notes selector or the lecturer's hook or component: the notes would ship with `/guide/lesson`.
  it('L04 the notes texts, the lecturer hooks and component and the page are imported only by the files of the contract', () => {
    const files = sourceFiles();
    expect(files.length, 'the scan sees the sources').toBeGreaterThan(200);
    expect(files).toContain('components/guide/LessonDeck.tsx');

    for (const [module, allowed] of LECTURER_ONLY) {
      const importers = importersOf(module, files);
      expect(importers.length, `${module} is imported at all`).toBeGreaterThan(0);
      expect(importers.filter((file) => !allowed.includes(file)), `${module} is imported by a file that must not`).toEqual([]);
    }

    // the two modules the contract names as the only readers of the notes: both do read them
    expect(importersOf('constants/guideNotesTexts', files)).toEqual(['components/admin/LecturerGuide.tsx', 'hooks/useGuideTimer.ts', 'hooks/useLecturerGuide.ts']);
  });
});
