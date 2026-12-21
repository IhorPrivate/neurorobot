import { describe, expect, it, vi } from 'vitest';

import { GUIDE_PUPIL_TEXTS } from './guidePupilTexts';
import * as en from './texts/en/guidePupilTexts';
import * as uk from './texts/uk/guidePupilTexts';

/** Every string leaf of a dictionary with its path, for example `SLIDES.goal.POINTS.1`. */
function leaves(value: unknown, path = ''): Array<[string, string]> {
  if (typeof value === 'string') return [[path, value]];
  if (typeof value !== 'object' || value === null) return [];
  return Object.entries(value).flatMap(([key, child]) => leaves(child, path === '' ? key : `${path}.${key}`));
}

const LIMITS = { TITLE: 32, LEAD: 90, POINT: 34, HINT: 40, DECK_LABEL: 40, EXIT: 12, FINISH: 12 } as const;
const SLIDE_IDS = ['goal', 'sensors', 'architect', 'trainer', 'score', 'start'] as const;
// the patterns of row D07 of dictionaries.test.ts
const PUNISHING = { uk: /програ(в|ла|ли|єш)|поразк|провал/i, en: /\byou (lost|lose)\b|game over|\bfail(ed|ure)?\b/i } as const;

describe('GUIDE_PUPIL_TEXTS', () => {
  // Red when a title grows past a 360 px slide, a key is missing in one language, a product term is renamed or a punishing word enters a lead.
  it('P02 same key paths in uk and en, no empty text, the length limits, the product terms, no punishing word; the selector is uk by default and en under the mock', async () => {
    const ukLeaves = leaves(uk.GUIDE_PUPIL_TEXTS);
    const enLeaves = leaves(en.GUIDE_PUPIL_TEXTS);
    expect(enLeaves.map(([path]) => path)).toEqual(ukLeaves.map(([path]) => path));

    const slideTexts = (dictionary: typeof uk.GUIDE_PUPIL_TEXTS | typeof en.GUIDE_PUPIL_TEXTS) => SLIDE_IDS.map((id) => dictionary.SLIDES[id]);
    for (const [language, dictionary, all] of [['uk', uk.GUIDE_PUPIL_TEXTS, ukLeaves], ['en', en.GUIDE_PUPIL_TEXTS, enLeaves]] as const) {
      for (const [path, text] of all) {
        expect(text.trim(), `${language} ${path} is empty`).not.toBe('');
        expect(text, `${language} ${path} punishes`).not.toMatch(PUNISHING[language]);
      }
      expect(dictionary.DECK_LABEL.length, `${language} DECK_LABEL`).toBeLessThanOrEqual(LIMITS.DECK_LABEL);
      expect(dictionary.EXIT.length, `${language} EXIT`).toBeLessThanOrEqual(LIMITS.EXIT);
      expect(dictionary.FINISH.length, `${language} FINISH`).toBeLessThanOrEqual(LIMITS.FINISH);
      for (const [index, slide] of slideTexts(dictionary).entries()) {
        const id = SLIDE_IDS[index];
        expect(slide.TITLE.length, `${language} ${String(id)} TITLE`).toBeLessThanOrEqual(LIMITS.TITLE);
        expect(slide.LEAD.length, `${language} ${String(id)} LEAD`).toBeLessThanOrEqual(LIMITS.LEAD);
        if ('POINTS' in slide) {
          expect(slide.POINTS, `${language} ${String(id)} POINTS`).toHaveLength(3);
          for (const point of slide.POINTS) expect(point.length, `${language} ${String(id)} point`).toBeLessThanOrEqual(LIMITS.POINT);
        }
        if ('HINT' in slide) expect(slide.HINT.length, `${language} ${String(id)} HINT`).toBeLessThanOrEqual(LIMITS.HINT);
      }
    }

    const ukAll = ukLeaves.map(([, text]) => text).join('\n');
    for (const term of ['Архітектор', 'Тренер', 'Запустити залік', 'Очки розвитку']) expect(ukAll).toContain(term);
    const enAll = enLeaves.map(([, text]) => text).join('\n');
    for (const term of ['Architect', 'Trainer']) expect(enAll).toContain(term);

    expect(GUIDE_PUPIL_TEXTS).toBe(uk.GUIDE_PUPIL_TEXTS);
    vi.resetModules();
    vi.doMock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
    try {
      const mocked = await import('./guidePupilTexts');
      // the modules are loaded again after the reset, so the dictionary is taken from the same load
      const freshEn = await import('./texts/en/guidePupilTexts');
      expect(mocked.GUIDE_PUPIL_TEXTS).toBe(freshEn.GUIDE_PUPIL_TEXTS);
    } finally {
      vi.doUnmock('@/utils/language');
      vi.resetModules();
    }
  });
});
