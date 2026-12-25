import { afterEach, describe, expect, it, vi } from 'vitest';

import { LESSON_GUIDE_SLIDES } from './guideLesson';
import { GUIDE_NOTES_TEXTS } from './guideNotesTexts';
import * as enArchitect from './texts/en/architectTexts';
import * as en from './texts/en/guideNotesTexts';
import * as enPlayer from './texts/en/playerTexts';
import * as ukArchitect from './texts/uk/architectTexts';
import * as uk from './texts/uk/guideNotesTexts';
import * as ukPlayer from './texts/uk/playerTexts';

/** Item counts and longest items of the three lists of a note (plan of feature 23, section 5). */
const LIMITS = {
  SAY: { min: 2, max: 4, length: 140 },
  ASK: { min: 1, max: 2, length: 110 },
  SHOW: { min: 1, max: 2, length: 110 },
} as const;
const LISTS = ['SAY', 'ASK', 'SHOW'] as const;
const SLIDE_IDS = LESSON_GUIDE_SLIDES.map((slide) => slide.id);

/** A quoted name of the product («Ручне налаштування ваг», “Set the weights by hand”): not an instruction of the note. */
const QUOTED = /«[^»]*»|“[^”]*”/g;
/** A change of a weight, as an instruction or a noun, in either word order and at most two words apart, inside one clause. */
const WEIGHT_CHANGE = {
  uk: /(змін|постав|встанов|збільш|зменш|налашт|підкру|пересун)\p{L}*\s+([\p{L}’]+\s+){0,2}ваг|(?<!\p{L})ваг\p{L}*\s+([\p{L}’]+\s+){0,2}(змін|збільш|зменш|налашт)/iu,
  en: /\b(chang|set|adjust|rais|lower|increas|decreas|mov|drag|tun)\p{L}*\s+([\p{L}’]+\s+){0,2}weight|\bweights?\s+([\p{L}’]+\s+){0,2}(chang|adjust|increas|decreas)/iu,
} as const;

type Notes = Readonly<Record<string, Readonly<Record<(typeof LISTS)[number], readonly string[]>>>>;

afterEach(() => {
  vi.doUnmock('@/utils/language');
  vi.resetModules();
});

describe('guide notes dictionaries', () => {
  // Red when the note of `score` is deleted (the ids differ), an `ASK` list is emptied, a list passes its limit, uk and en differ in counts, a label is empty
  // or the selector keeps uk under the English mock (`const D = uk`).
  it('L03 a note for each of the 13 ids and no other, list sizes and lengths, same counts in uk and en, labels, selectors', async () => {
    for (const dictionary of [uk.GUIDE_NOTES_TEXTS, en.GUIDE_NOTES_TEXTS]) {
      const notes: Notes = dictionary.NOTES;
      expect(Object.keys(notes).sort()).toEqual([...SLIDE_IDS].sort());
      for (const id of SLIDE_IDS) {
        for (const list of LISTS) {
          const items = notes[id]?.[list] ?? [];
          const limit = LIMITS[list];
          expect(items.length, `${id} ${list} count`).toBeGreaterThanOrEqual(limit.min);
          expect(items.length, `${id} ${list} count`).toBeLessThanOrEqual(limit.max);
          for (const item of items) {
            expect(item.trim(), `${id} ${list}`).not.toBe('');
            expect(item.length, `${id} ${list} "${item}"`).toBeLessThanOrEqual(limit.length);
          }
        }
      }
    }
    const ukNotes: Notes = uk.GUIDE_NOTES_TEXTS.NOTES;
    const enNotes: Notes = en.GUIDE_NOTES_TEXTS.NOTES;
    for (const id of SLIDE_IDS) for (const list of LISTS) expect(enNotes[id]?.[list].length, `${id} ${list} in en`).toBe(ukNotes[id]?.[list].length);

    for (const dictionary of [uk.GUIDE_NOTES_TEXTS, en.GUIDE_NOTES_TEXTS]) {
      for (const [group, labels] of [['VIEW', dictionary.VIEW], ['TIMER', dictionary.TIMER]] as const) {
        expect(Object.keys(labels).length, group).toBeGreaterThan(0);
        for (const [key, label] of Object.entries(labels)) expect(label.trim(), `${group}.${key}`).not.toBe('');
      }
    }
    expect(Object.keys(en.GUIDE_NOTES_TEXTS.VIEW)).toEqual(Object.keys(uk.GUIDE_NOTES_TEXTS.VIEW));
    expect(Object.keys(en.GUIDE_NOTES_TEXTS.TIMER)).toEqual(Object.keys(uk.GUIDE_NOTES_TEXTS.TIMER));

    expect(GUIDE_NOTES_TEXTS).toBe(uk.GUIDE_NOTES_TEXTS);
    vi.resetModules();
    vi.doMock('@/utils/language', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), LANGUAGE: 'en' as const }));
    const english = await import('./guideNotesTexts');
    expect(english.GUIDE_NOTES_TEXTS).toBe((await import('./texts/en/guideNotesTexts')).GUIDE_NOTES_TEXTS);
  });

  // Red when a note quotes a name the product does not show («Finish level» for «Finish the level», «Scoring» for «How scoring works», «Pause» for «Paused»), or when the note of
  // `weights` tells the lecturer to change a weight, in any wording («змініть вагу», “change a weight”): the slide has no control for it.
  it('L03 the notes quote the product names by their keys and promise no weight change on the slide', () => {
    const joined = (dictionary: typeof uk.GUIDE_NOTES_TEXTS | typeof en.GUIDE_NOTES_TEXTS, id: 'run' | 'score' | 'go' | 'weights'): string => {
      const note = dictionary.NOTES[id];
      return [...note.SAY, ...note.ASK, ...note.SHOW].join('\n');
    };

    expect(joined(uk.GUIDE_NOTES_TEXTS, 'run')).toContain(`«${ukPlayer.SHELL_TEXTS.STAGE_COMPLETE.ASK}»`);
    expect(joined(uk.GUIDE_NOTES_TEXTS, 'score')).toContain(`«${ukArchitect.ARCHITECT_TEXTS.RULES.TITLE}»`);
    expect(joined(uk.GUIDE_NOTES_TEXTS, 'go')).toContain(`«${ukPlayer.SHELL_TEXTS.PAUSE.TITLE}»`);
    expect(joined(en.GUIDE_NOTES_TEXTS, 'run')).toContain(`“${enPlayer.SHELL_TEXTS.STAGE_COMPLETE.ASK}”`);
    expect(joined(en.GUIDE_NOTES_TEXTS, 'score')).toContain(`“${enArchitect.ARCHITECT_TEXTS.RULES.TITLE}”`);
    expect(joined(en.GUIDE_NOTES_TEXTS, 'go')).toContain(`“${enPlayer.SHELL_TEXTS.PAUSE.TITLE}”`);
    expect(joined(uk.GUIDE_NOTES_TEXTS, 'weights').replace(QUOTED, '')).not.toMatch(WEIGHT_CHANGE.uk);
    expect(joined(en.GUIDE_NOTES_TEXTS, 'weights').replace(QUOTED, '')).not.toMatch(WEIGHT_CHANGE.en);
  });
});
