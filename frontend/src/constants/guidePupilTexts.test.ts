import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { describe, expect, it, vi } from 'vitest';

import { GUIDE_PUPIL_TEXTS } from './guidePupilTexts';
import * as enArchitect from './texts/en/architectTexts';
import * as enGuide from './texts/en/guideTexts';
import * as en from './texts/en/guidePupilTexts';
import * as enPlayer from './texts/en/playerTexts';
import * as enTrainer from './texts/en/trainerTexts';
import * as enUi from './texts/en/uiTexts';
import * as ukArchitect from './texts/uk/architectTexts';
import * as ukGuide from './texts/uk/guideTexts';
import * as uk from './texts/uk/guidePupilTexts';
import * as ukPlayer from './texts/uk/playerTexts';
import * as ukTrainer from './texts/uk/trainerTexts';
import * as ukUi from './texts/uk/uiTexts';
import * as ukWorld from './texts/uk/worldTexts';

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

type SlideId = (typeof SLIDE_IDS)[number];

/** Flat text of one slide: title, lead, points and hint. */
function slideText(dictionary: typeof uk.GUIDE_PUPIL_TEXTS | typeof en.GUIDE_PUPIL_TEXTS, id: SlideId): string {
  return leaves(dictionary.SLIDES[id]).map(([, text]) => text).join('\n');
}

/**
 * The game's own names that each slide quotes, taken by key from the game's dictionaries of each language: a rename in the game
 * must turn P02 red. Only `Demo training` (en) is a literal: it is the server manifest's title, which the client does not hold.
 */
function quotedTerms(language: 'uk' | 'en'): Array<[SlideId, string]> {
  const stages = language === 'uk' ? ukPlayer.STAGE_TITLES : enPlayer.STAGE_TITLES;
  const tabs = language === 'uk' ? ukUi.PLAYER_TAB_LABELS : enUi.PLAYER_TAB_LABELS;
  const architect = language === 'uk' ? ukArchitect.ARCHITECT_TEXTS : enArchitect.ARCHITECT_TEXTS;
  const game = language === 'uk' ? ukGuide.GUIDE_TEXTS : enGuide.GUIDE_TEXTS;
  const trainer = language === 'uk' ? ukTrainer.TRAINER_TEXTS : enTrainer.TRAINER_TEXTS;
  const states = language === 'uk' ? ukUi.ROBOT_STATES : enUi.ROBOT_STATES;
  const currency = language === 'uk' ? ukPlayer.CURRENCY : enPlayer.CURRENCY;
  const demo = language === 'uk' ? (ukWorld.WORLD_TEXTS.robotics?.items['train.demo']?.title ?? '') : 'Demo training';
  return [
    ['architect', stages[1]],
    ['architect', demo],
    ['architect', tabs.brain],
    ['architect', architect.ARCHITECT.CHOOSE],
    ['architect', architect.ARCHITECT.APPLY],
    ['architect', tabs.map],
    ['architect', architect.ATTEMPT.START],
    ['trainer', stages[2]],
    ['trainer', currency],
    ['trainer', trainer.TRAINING.NO_GUARANTEE],
    ['trainer', game.TRAINING.TRAIN],
    ['start', states.MISTAKE],
  ];
}

/** The levels of the world's manifest: the first `json` block of the contract, read as row X04 of `dictionaries.test.ts` does. */
function manifestLevels(): Array<{ name: string }> {
  const markdown = readFileSync(resolve(import.meta.dirname, '../../../docs/contracts/robotics-world-v1.md'), 'utf8');
  const json = /```json\n([\s\S]*?)```/.exec(markdown)?.[1];
  if (json === undefined) throw new Error('no JSON block in robotics-world-v1.md');
  return (JSON.parse(json) as { levels: Array<{ name: string }> }).levels;
}

const LEVELS = manifestLevels().length;

describe('GUIDE_PUPIL_TEXTS', () => {
  // Red when a title grows past a 360 px slide, a key is missing in one language, a name the slides quote is renamed in the game's dictionaries or a punishing word enters a lead.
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

    // the quoted names of the six slides are the game's own, by key; English is compared in lower case ("development points" is a phrase, not a title)
    for (const [language, dictionary] of [['uk', uk.GUIDE_PUPIL_TEXTS], ['en', en.GUIDE_PUPIL_TEXTS]] as const) {
      for (const [id, term] of quotedTerms(language)) {
        expect(term, `${language} ${id}: the game's term is empty`).not.toBe('');
        expect(slideText(dictionary, id).toLowerCase(), `${language} slide ${id} quotes "${term}"`).toContain(term.toLowerCase());
      }
    }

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

  // Red when the first point of slide `goal` lists the two levels again ("Levels: “Architect” and “Trainer”"), or loses the number of levels or the word for level.
  it('G02 the first point of the pupil\'s goal slide names the number of levels of the contract and no list of two, in uk and en', () => {
    for (const [language, dictionary, word, second] of [
      ['uk', uk.GUIDE_PUPIL_TEXTS, 'рівн', ukPlayer.STAGE_TITLES[2]],
      ['en', en.GUIDE_PUPIL_TEXTS, 'level', enPlayer.STAGE_TITLES[2]],
    ] as const) {
      const point = dictionary.SLIDES.goal.POINTS[0];
      expect(point, language).toContain(String(LEVELS));
      expect(point.toLowerCase(), language).toContain(word);
      expect(point, language).not.toContain(second);
    }
  });
});
