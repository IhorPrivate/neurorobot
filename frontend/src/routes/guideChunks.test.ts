import { readdirSync, readFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

import { describe, expect, it } from 'vitest';

const SRC = resolve(import.meta.dirname, '..');
const HOOKS = ['useDeckNavigation', 'useGuideDeck', 'useSensorsWidget', 'useTrainingWidget', 'useScoreWidget', 'useGuideEntryLink'].map((name) => `hooks/${name}.ts`);

/** Source files (not tests, not styles) directly in a directory under `src`. */
function sourcesIn(directory: string): string[] {
  return readdirSync(join(SRC, directory))
    .filter((name) => /\.tsx?$/.test(name) && !name.includes('.test.'))
    .map((name) => `${directory}/${name}`);
}

/** Every module specifier a file imports: `from '...'`, `import '...'` and `import('...')`. */
function importsOf(file: string): string[] {
  const text = readFileSync(join(SRC, file), 'utf8');
  return [...text.matchAll(/(?:from|import)\s*\(?\s*['"]([^'"]+)['"]/g)].map((match) => match[1] ?? '');
}

describe('guide chunk boundaries', () => {
  // Red when a guide file imports a service, an admin context or tree, or the teacher's notes: a pupil's phone would load teacher code.
  it('D29 no file of the guide imports services, admin contexts, the admin tree or guideNotesTexts; the entry link imports nothing of the deck; no index.ts in components/guide', () => {
    const guideFiles = [...sourcesIn('components/guide'), ...sourcesIn('pages/guide'), 'routes/GuideRoutes.tsx', ...HOOKS];
    const forbidden = /^@\/services|@\/context\/Admin|pages\/admin|components\/admin|guideNotesTexts/;
    expect(guideFiles.length).toBeGreaterThan(14);
    for (const file of guideFiles) {
      const imports = importsOf(file);
      expect(imports.length, file).toBeGreaterThan(0);
      expect(imports.filter((specifier) => forbidden.test(specifier)), file).toEqual([]);
    }

    const deck = /Guide(Deck|SlideView|Art)|Widget|useDeckNavigation|guideTexts|constants\/guide|utils\/guide/;
    for (const file of ['components/guide/GuideEntryLink.tsx', 'hooks/useGuideEntryLink.ts']) {
      expect(importsOf(file).filter((specifier) => deck.test(specifier)), file).toEqual([]);
    }

    expect(readdirSync(join(SRC, 'components/guide')).filter((name) => name.startsWith('index.'))).toEqual([]);
  });
});
