import { afterEach, describe, expect, it, vi } from 'vitest';

import { ITEMS, LEVELS } from '@/test/worldContract';

import { LESSON_GUIDE_SLIDES } from './guideLesson';
import { GUIDE_NOTES_TEXTS } from './guideNotesTexts';
import * as enArchitect from './texts/en/architectTexts';
import * as en from './texts/en/guideNotesTexts';
import * as enPlayer from './texts/en/playerTexts';
import * as ukArchitect from './texts/uk/architectTexts';
import * as uk from './texts/uk/guideNotesTexts';
import * as ukPlayer from './texts/uk/playerTexts';
import { WORLD_TEXTS } from './texts/uk/worldTexts';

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

/** The English name of level `n`, from the manifest. */
const enName = (n: number): string => {
  const name = LEVELS.find((level) => level.number === n)?.name;
  if (name === undefined) throw new Error(`the manifest has no level ${String(n)}`);
  return name;
};

/** The Ukrainian name of level `n`, as the game's own dictionary has it. */
const ukName = (n: 3 | 4 | 5): string => {
  const name = WORLD_TEXTS.robotics?.levels[n];
  if (name === undefined) throw new Error(`no Ukrainian name of level ${String(n)}`);
  return name;
};

/** The title of the free pack of levels 3 to 5, in Ukrainian (the game's dictionary) and in English (the manifest). */
const starterPack = (): { uk: string; en: string } => {
  const ukTitle = WORLD_TEXTS.robotics?.items['train.starter']?.title;
  const enTitle = ITEMS.find((item) => item.key === 'train.starter')?.name;
  if (ukTitle === undefined || enTitle === undefined) throw new Error('no title of train.starter');
  return { uk: ukTitle, en: enTitle };
};

/** Item `index` of the `SAY` list of the note `id`; a missing item fails here. */
function say(dictionary: typeof uk.GUIDE_NOTES_TEXTS | typeof en.GUIDE_NOTES_TEXTS, id: 'loop' | 'trainer' | 'training' | 'rating', index: number): string {
  const item: string | undefined = dictionary.NOTES[id].SAY[index];
  if (item === undefined) throw new Error(`no ${id}.SAY[${String(index)}]`);
  return item;
}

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

  // Red when the second item of `loop` says the teacher opens level 2 only, or the third loses the 30 minutes or the 8 minutes of a further level.
  it('G03 the loop note says the teacher opens each next level and what a longer lesson takes, in uk and en', () => {
    for (const [dictionary, next, old] of [[uk.GUIDE_NOTES_TEXTS, 'наступн', 'рівень 2'], [en.GUIDE_NOTES_TEXTS, 'next', 'level 2']] as const) {
      const opening = say(dictionary, 'loop', 1);
      expect(opening.toLowerCase()).toContain(next);
      expect(opening).toContain(String(LEVELS.length));
      expect(opening.toLowerCase()).not.toContain(old);
      expect(say(dictionary, 'loop', 2)).toContain('30');
      expect(say(dictionary, 'loop', 2)).toContain('8');
    }
  });

  // Red when the note of level 3 or of level 4 is deleted from `trainer`, or loses the level's number, name or idea, the title of the free pack (a pack renamed in the game) or the range of the finish sensors.
  it('G04 the trainer note has one item for level 3 and one for level 4, each with its idea, in uk and en', () => {
    // the 4 cells mirror `RoboticsMaps.goalSensorRange(4)`: the manifest does not carry the range
    for (const [dictionary, third, fourth, map, sensors, pack, levelFour, range] of [
      [uk.GUIDE_NOTES_TEXTS, ukName(3), ukName(4), 'карт', 'датчики фінішу', starterPack().uk, 'Рівень 4', '4 клітинки'],
      [en.GUIDE_NOTES_TEXTS, enName(3), enName(4), 'map', 'finish sensors', starterPack().en, 'Level 4', '4 cells'],
    ] as const) {
      const three = say(dictionary, 'trainer', 2);
      expect(three).toContain('3');
      expect(three).toContain(third);
      expect(three.toLowerCase()).toContain(map);
      expect(three).toContain(pack);
      const four = say(dictionary, 'trainer', 3);
      expect(four).toContain(levelFour);
      expect(four).toContain(range);
      expect(four).toContain(fourth);
      expect(four.toLowerCase()).toContain(sensors);
    }
  });

  // Red when the note of level 5 loses the level's number or name, or calls the practice or the scored map by another word («тренувальних» for «навчальних»).
  it('G05 the training note names level 5, its practice maps and its scored map, in uk and en', () => {
    for (const [dictionary, name, practice, scored] of [
      [uk.GUIDE_NOTES_TEXTS, ukName(5), 'навчальн', 'заліков'],
      [en.GUIDE_NOTES_TEXTS, enName(5), 'practice', 'scored'],
    ] as const) {
      const five = say(dictionary, 'training', 2);
      expect(five).toContain('5');
      expect(five).toContain(name);
      expect(five.toLowerCase()).toContain(practice);
      expect(five.toLowerCase()).toContain(scored);
    }
  });

  // Red when the third item of `rating` is deleted, or no longer says that the values go down when a level opens.
  it('G06 the rating note warns that the table values go down when a level opens, in uk and en', () => {
    for (const [dictionary, down, level] of [[uk.GUIDE_NOTES_TEXTS, 'зменш', 'рівн'], [en.GUIDE_NOTES_TEXTS, 'go down', 'level']] as const) {
      const warning = say(dictionary, 'rating', 2).toLowerCase();
      expect(warning).toContain(down);
      expect(warning).toContain(level);
    }
  });

  // Red when a `SAY` item is lost or added on any slide (a fifth item of `trainer`), in either language.
  it('G07 every note has its number of SAY items: three on loop, training, rating and architect, four on trainer, two elsewhere', () => {
    const counts: Readonly<Record<string, number>> = { architect: 3, loop: 3, rating: 3, trainer: 4, training: 3 };
    const expected = Object.fromEntries(SLIDE_IDS.map((id) => [id, counts[id] ?? 2]));
    for (const [language, dictionary] of [['uk', uk.GUIDE_NOTES_TEXTS], ['en', en.GUIDE_NOTES_TEXTS]] as const) {
      const notes: Notes = dictionary.NOTES;
      expect(Object.fromEntries(Object.entries(notes).map(([id, note]) => [id, note.SAY.length])), language).toEqual(expected);
    }
  });
});
