import { afterEach, describe, expect, it, vi } from 'vitest';

import { GUIDE_TEXTS as SELECTED } from './guideTexts';
import { GUIDE_TEXTS as EN } from './texts/en/guideTexts';
import { SHELL_TEXTS as EN_SHELL } from './texts/en/playerTexts';
import { GUIDE_TEXTS as UK } from './texts/uk/guideTexts';
import { SHELL_TEXTS as UK_SHELL } from './texts/uk/playerTexts';
import { WORLD_TEXTS } from './texts/uk/worldTexts';

type Dictionary = Record<string, unknown>;

/** Every leaf of a dictionary: its path and its kind (`string`, or `function/<arity>`). */
function leaves(value: unknown, path: string, out = new Map<string, string>()): Map<string, string> {
  if (typeof value === 'string') out.set(path, 'string');
  else if (typeof value === 'function') out.set(path, `function/${String(value.length)}`);
  else if (Array.isArray(value)) value.forEach((item, i) => leaves(item, `${path}.${String(i)}`, out));
  else if (typeof value === 'object' && value !== null) for (const key of Object.keys(value).sort()) leaves((value as Dictionary)[key], `${path}.${key}`, out);
  return out;
}

/** Every text of a dictionary, the functions called with sample arguments. */
function allTexts(dictionary: typeof UK | typeof EN): string[] {
  const texts = [...leaves(dictionary, 'G').keys()].flatMap((path) => {
    const value = path.split('.').slice(1).reduce<unknown>((v, key) => (v as Dictionary)[key], dictionary);
    return typeof value === 'string' ? [value] : [];
  });
  const { DECK, SENSORS, TRAINING } = dictionary;
  return [
    ...texts,
    DECK.POSITION(2, 6),
    dictionary.ART_WORDS.ATTEMPT(1),
    SENSORS.CHOSEN('x'),
    SENSORS.WEIGHT_OF('x', true),
    SENSORS.WEIGHT_OF('x', false),
    TRAINING.EPISODES(30),
    TRAINING.SUCCESS(35),
  ];
}

describe('guide texts', () => {
  afterEach(() => {
    vi.doUnmock('@/utils/language');
    vi.resetModules();
  });

  // Red when a key is missing in en, or an uk sensor word drifts from the glossary of the world texts.
  it('D28 uk and en have the same key paths and kinds; no empty text; every function returns clean text; uk sensor and action words equal WORLD_TEXTS.robotics', () => {
    expect([...leaves(EN, 'G')]).toEqual([...leaves(UK, 'G')]);
    for (const dictionary of [UK, EN]) {
      for (const text of allTexts(dictionary)) {
        expect(text.trim()).not.toBe('');
        expect(text).not.toMatch(/undefined|NaN|[{}]/);
      }
    }
    expect(UK.DECK.POSITION(2, 6)).toContain('2');
    expect(EN.DECK.POSITION(2, 6)).toBe('Slide 2 of 6');

    const robotics = WORLD_TEXTS.robotics;
    if (robotics === undefined) throw new Error('no robotics texts');
    for (const key of ['wall_ahead', 'goal_left', 'goal_right'] as const) expect(UK.SENSORS.SENSOR[key]).toBe(robotics.observations[key]?.title);
    expect(UK.SENSORS.ACTION).toEqual({
      forward: robotics.actions.MOVE_FORWARD?.title,
      left: robotics.actions.MOVE_LEFT?.title,
      right: robotics.actions.MOVE_RIGHT?.title,
    });
  });

  // Red when a word of `WEIGHT_OF` drifts from the one the game shows for a sensor (the guide keeps its own copy, so that it does not load the player's dictionary).
  it('D28 WEIGHT_OF names the sensor and its state with the words of the game, in both languages', () => {
    for (const [guide, shell] of [
      [UK, UK_SHELL],
      [EN, EN_SHELL],
    ] as const) {
      expect(guide.SENSORS.WEIGHT_OF('x', true)).toBe(`x (${shell.STATIC_CHECK.SENSOR_ON}):`);
      expect(guide.SENSORS.WEIGHT_OF('x', false)).toBe(`x (${shell.STATIC_CHECK.SENSOR_OFF}):`);
    }
  });

  it('D28 every label is within the limits of the texts brief; no punishing word', () => {
    for (const dictionary of [UK, EN]) {
      const { DECK, ART, ART_WORDS, SENSORS, TRAINING, SCORE } = dictionary;
      const limits: ReadonlyArray<readonly [string, number, readonly string[]]> = [
        ['buttons', 12, [DECK.PREV, DECK.NEXT]],
        ['progress', 30, [DECK.PROGRESS]],
        ['art', 60, Object.values(ART)],
        ['loop words', 10, ART_WORDS.LOOP],
        ['layer words', 16, ART_WORDS.LAYERS],
        ['attempt words', 14, [ART_WORDS.ATTEMPT(1), ART_WORDS.ATTEMPT(3)]],
        ['titles', 40, [SENSORS.TITLE, TRAINING.TITLE, SCORE.TITLE, TRAINING.NOTE]],
        ['short words', 12, [SENSORS.SCORE, SENSORS.WEIGHT, SCORE.COLLISIONS, SCORE.STEPS]],
        ['sensor and action', 20, [...Object.values(SENSORS.SENSOR), ...Object.values(SENSORS.ACTION)]],
        ['train', 16, [TRAINING.TRAIN]],
        ['reset', 14, [TRAINING.RESET]],
        ['figures', 24, [TRAINING.EPISODES(30), TRAINING.EPISODES(120), TRAINING.SUCCESS(35), TRAINING.SUCCESS(100)]],
        ['chart', 50, [TRAINING.CHART]],
        ['steppers', 24, [SCORE.STEPPER.collisions.less, SCORE.STEPPER.collisions.more, SCORE.STEPPER.steps.less, SCORE.STEPPER.steps.more]],
        ['formula', 60, [SCORE.FORMULA]],
      ];
      for (const [name, limit, texts] of limits) for (const text of texts) expect(text.length, `${name}: ${text}`).toBeLessThanOrEqual(limit);
      // The alternative text of `loop` names the four words the picture shows.
      for (const word of ART_WORDS.LOOP) expect(ART.loop.toLowerCase(), word).toContain(word.toLowerCase());
    }
    for (const text of allTexts(UK)) expect(text).not.toMatch(/програ(в|ла|ли|єш)|поразк|провал/i);
    for (const text of allTexts(EN)) expect(text).not.toMatch(/\byou (lost|lose)\b|game over|\bfail(ed|ure)?\b/i);
  });

  // Red when the selector keeps the Ukrainian dictionary under an English page (`const D = uk`).
  it('D28 the selector is uk by default and en under the English mock', async () => {
    expect(SELECTED).toBe(UK);

    vi.resetModules();
    vi.doMock('@/utils/language', async (orig) => ({ ...(await orig<Record<string, unknown>>()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));
    const english = await import('./guideTexts');

    expect(english.GUIDE_TEXTS.DECK.PREV).toBe(EN.DECK.PREV);
    expect(english.GUIDE_TEXTS.SENSORS.ACTION).toEqual(EN.SENSORS.ACTION);
    expect(english.GUIDE_TEXTS.DECK.PREV).not.toBe(UK.DECK.PREV);
  });
});
