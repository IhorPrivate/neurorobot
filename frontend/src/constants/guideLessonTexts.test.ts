import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { afterEach, describe, expect, it, vi } from 'vitest';

import { GUIDE_LESSON_TEXTS } from './guideLessonTexts';
import { CURRENCY, STAGE_TITLES } from './playerTexts';
import { STRATEGY_NAMES } from './trainerTexts';
import * as en from './texts/en/guideLessonTexts';
import * as enNotes from './texts/en/guideNotesTexts';
import * as enPupil from './texts/en/guidePupilTexts';
import * as enPlayer from './texts/en/playerTexts';
import * as enUi from './texts/en/uiTexts';
import * as enTrainer from './texts/en/trainerTexts';
import * as uk from './texts/uk/guideLessonTexts';
import * as ukNotes from './texts/uk/guideNotesTexts';
import * as ukPupil from './texts/uk/guidePupilTexts';
import * as ukUi from './texts/uk/uiTexts';

/** Longest texts of a slide and of the deck, in characters (plan of feature 23, section 5). */
const LIMITS = { TITLE: 32, LEAD: 90, POINT: 34, HINT: 40, DECK_LABEL: 40, EXIT: 12 } as const;
/** The wordings of the claim that the game has exactly two levels, in both languages. */
const TWO_LEVELS_CLAIMS: readonly RegExp[] = [
  // the heading or lead of a list of the levels
  /(два рівні|two levels)\s*:/i,
  // a list of exactly two quoted level names
  /(рівні|levels):\s*[«“][^»”]+[»”]\s*(і|та|and)\s*[«“][^»”]+[»”]/i,
  // a sentence about the game itself
  /((у|в) грі|гра має)( є)?( лише| тільки| всього)? два рівні|гра складається з( лише| тільки)? двох рівнів/i,
  /(there are|(the )?game (has|consists of))( only| just)? two levels/i,
  // level 2 as the one the teacher opens for everyone
  /рівень 2 для всіх|opens level 2/i,
];
const SLIDE_IDS = Object.keys(uk.GUIDE_LESSON_TEXTS.SLIDES) as ReadonlyArray<keyof typeof uk.GUIDE_LESSON_TEXTS.SLIDES>;

/** Every leaf of a dictionary as `path -> text`; arrays are walked by index. */
function leaves(value: unknown, path = ''): Array<[string, string]> {
  if (typeof value === 'string') return [[path, value]];
  if (typeof value !== 'object' || value === null) throw new Error(`${path} is neither text nor a group`);
  return Object.entries(value).flatMap(([key, child]) => leaves(child, path === '' ? key : `${path}.${key}`));
}

/** The text of every slide of a dictionary, one string. */
const textOf = (dictionary: typeof uk.GUIDE_LESSON_TEXTS | typeof en.GUIDE_LESSON_TEXTS): string => leaves(dictionary).map(([, text]) => text).join('\n');

/** The levels of the world's manifest: the first `json` block of the contract, read as row X04 of `dictionaries.test.ts` does. */
function manifestLevels(): Array<{ name: string }> {
  const markdown = readFileSync(resolve(import.meta.dirname, '../../../docs/contracts/robotics-world-v1.md'), 'utf8');
  const json = /```json\n([\s\S]*?)```/.exec(markdown)?.[1];
  if (json === undefined) throw new Error('no JSON block in robotics-world-v1.md');
  return (JSON.parse(json) as { levels: Array<{ name: string }> }).levels;
}

const LEVELS = manifestLevels().length;

afterEach(() => {
  vi.doUnmock('@/utils/language');
  vi.resetModules();
});

describe('guide lesson dictionaries', () => {
  // Red when: a slide is deleted from en (key paths differ), a text is emptied, a title grows to 60 characters, a point passes 34, a slide has both or neither
  // of POINTS and HINT, the selector keeps uk under the English mock (`const D = uk`), a product term leaves the slides or a punishing word enters them.
  it('L02 same key paths, no empty text, every limit, POINTS or HINT as the contract, selectors, product terms, no punishing word', async () => {
    const ukLeaves = leaves(uk.GUIDE_LESSON_TEXTS);
    const enLeaves = leaves(en.GUIDE_LESSON_TEXTS);
    expect(enLeaves.map(([path]) => path)).toEqual(ukLeaves.map(([path]) => path));
    expect(SLIDE_IDS).toHaveLength(13);
    expect(Object.keys(en.GUIDE_LESSON_TEXTS.SLIDES)).toEqual(SLIDE_IDS);
    for (const [path, text] of [...ukLeaves, ...enLeaves]) expect(text.trim(), path).not.toBe('');

    for (const dictionary of [uk.GUIDE_LESSON_TEXTS, en.GUIDE_LESSON_TEXTS]) {
      expect(dictionary.DECK_LABEL.length, 'DECK_LABEL').toBeLessThanOrEqual(LIMITS.DECK_LABEL);
      expect(dictionary.EXIT.length, 'EXIT').toBeLessThanOrEqual(LIMITS.EXIT);
      for (const id of SLIDE_IDS) {
        const slide: { TITLE: string; LEAD: string; POINTS?: readonly string[]; HINT?: string } = dictionary.SLIDES[id];
        expect(slide.TITLE.length, `${id} TITLE`).toBeLessThanOrEqual(LIMITS.TITLE);
        expect(slide.LEAD.length, `${id} LEAD`).toBeLessThanOrEqual(LIMITS.LEAD);
        expect(slide.POINTS === undefined, `${id} has POINTS xor HINT`).not.toBe(slide.HINT === undefined);
        if (slide.POINTS !== undefined) {
          expect(slide.POINTS, `${id} POINTS`).toHaveLength(3);
          for (const point of slide.POINTS) expect(point.length, `${id} point "${point}"`).toBeLessThanOrEqual(LIMITS.POINT);
        }
        if (slide.HINT !== undefined) expect(slide.HINT.length, `${id} HINT`).toBeLessThanOrEqual(LIMITS.HINT);
      }
    }
    expect(SLIDE_IDS.filter((id) => 'HINT' in uk.GUIDE_LESSON_TEXTS.SLIDES[id])).toEqual(['sensors', 'weights', 'score', 'training']);

    expect(GUIDE_LESSON_TEXTS).toBe(uk.GUIDE_LESSON_TEXTS);
    vi.resetModules();
    vi.doMock('@/utils/language', async (importOriginal) => ({ ...(await importOriginal<Record<string, unknown>>()), LANGUAGE: 'en' as const }));
    const english = await import('./guideLessonTexts');
    expect(english.GUIDE_LESSON_TEXTS).toBe((await import('./texts/en/guideLessonTexts')).GUIDE_LESSON_TEXTS);

    expect(uk.GUIDE_LESSON_TEXTS.SLIDES.architect.TITLE).toContain(STAGE_TITLES[1]);
    expect(uk.GUIDE_LESSON_TEXTS.SLIDES.trainer.TITLE).toContain(STAGE_TITLES[2]);
    expect(en.GUIDE_LESSON_TEXTS.SLIDES.architect.TITLE).toContain(enPlayer.STAGE_TITLES[1]);
    expect(en.GUIDE_LESSON_TEXTS.SLIDES.trainer.TITLE).toContain(enPlayer.STAGE_TITLES[2]);
    for (const name of Object.values(STRATEGY_NAMES)) expect(uk.GUIDE_LESSON_TEXTS.SLIDES.trainer.LEAD, name).toContain(name);
    for (const name of Object.values(enTrainer.STRATEGY_NAMES)) expect(en.GUIDE_LESSON_TEXTS.SLIDES.trainer.LEAD, name).toContain(name);
    expect(textOf(uk.GUIDE_LESSON_TEXTS).toLowerCase()).toContain(CURRENCY.toLowerCase());
    expect(textOf(en.GUIDE_LESSON_TEXTS).toLowerCase()).toContain(enPlayer.CURRENCY.toLowerCase());

    expect(textOf(uk.GUIDE_LESSON_TEXTS)).not.toMatch(/програ(в|ла|ли|єш)|поразк|провал/i);
    expect(textOf(en.GUIDE_LESSON_TEXTS)).not.toMatch(/\byou (lost|lose)\b|game over|\bfail(ed|ure)?\b/i);
  });

  // Red when a slide sends the class to a queue («Натисни «Готово» у черзі»): the only queue of the product is the one of a training job, and it has no such button.
  it('L02 no Ukrainian text of the class deck names a queue, in any case of the word, singular or plural', () => {
    expect(textOf(uk.GUIDE_LESSON_TEXTS)).not.toMatch(/(?<!\p{L})чер(зі|г(а|и|у|ою|о|ам|ами|ах)?)(?!\p{L})/iu);
  });

  // Red when the Ukrainian rules slide says the scored runs are for the whole game (no «на рівні»), when the English slide calls the score «points», or when the
  // rating slide names a table that the board does not have («Overall rating» for «Overall»).
  it('L02 the rules slide says per level, the score slide says score, the rating slide names the board table by its key', () => {
    expect(uk.GUIDE_LESSON_TEXTS.SLIDES.loop.POINTS[1], 'uk: the scored runs are per level').toMatch(/рівні/);
    expect(en.GUIDE_LESSON_TEXTS.SLIDES.loop.POINTS[1], 'en: the scored runs are per level').toMatch(/\beach\b/);
    expect(en.GUIDE_LESSON_TEXTS.SLIDES.score.TITLE).not.toMatch(/points/i);
    expect(uk.GUIDE_LESSON_TEXTS.SLIDES.rating.POINTS[0]).toBe(ukUi.UI_TEXTS.BOARD.OVERALL);
    expect(en.GUIDE_LESSON_TEXTS.SLIDES.rating.POINTS[0]).toBe(enUi.UI_TEXTS.BOARD.OVERALL);
  });

  // Red when the first point of slide `loop` says two levels again («Два рівні», "Two levels"), loses the number or the word for level, a point is added or removed, or passes 34.
  it('G01 the first point of the class deck\'s loop slide names the number of levels of the contract, in uk and en', () => {
    for (const [language, dictionary, word, two] of [['uk', uk.GUIDE_LESSON_TEXTS, 'рівн', 'два'], ['en', en.GUIDE_LESSON_TEXTS, 'level', 'two']] as const) {
      const points = dictionary.SLIDES.loop.POINTS;
      expect(points, language).toHaveLength(3);
      for (const point of points) expect(point.length, `${language} "${point}"`).toBeLessThanOrEqual(LIMITS.POINT);
      expect(points[0], language).toContain(String(LEVELS));
      expect(points[0].toLowerCase(), language).toContain(word);
      expect(points[0].toLowerCase(), language).not.toContain(two);
    }
  });

  // Red when a guide text says the game has two levels: «Два рівні:» or a two-name «Рівні:» list as a heading, "the game has two levels", or level 2 as the one opened for
  // everyone (any of the three reworded strings put back). Lesson time («два рівні займають 30 хвилин») is not that claim.
  it('G08 no text of the three guide dictionaries, in uk or en, says the game has exactly two levels', () => {
    const dictionaries = {
      'uk deck': uk.GUIDE_LESSON_TEXTS,
      'en deck': en.GUIDE_LESSON_TEXTS,
      'uk pupil': ukPupil.GUIDE_PUPIL_TEXTS,
      'en pupil': enPupil.GUIDE_PUPIL_TEXTS,
      'uk notes': ukNotes.GUIDE_NOTES_TEXTS,
      'en notes': enNotes.GUIDE_NOTES_TEXTS,
    };
    const found = Object.entries(dictionaries).flatMap(([name, dictionary]) =>
      leaves(dictionary)
        .filter(([, text]) => TWO_LEVELS_CLAIMS.some((claim) => claim.test(text)))
        .map(([path, text]) => `${name} ${path}: ${text}`),
    );
    expect(found).toEqual([]);
  });
});
