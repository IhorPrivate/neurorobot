import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { describe, expect, expectTypeOf, it } from 'vitest';

import { plural, pluralCategory, type PluralForms, type TextShape } from './shape';

/** The block of the contract (plan.md section 5) that `shape.ts` must equal byte for byte. */
const CONTRACT = "import type { TrainingStrategy } from '@/types';\n/** A dictionary value with every string literal widened to string; keys and function signatures kept. */\nexport type TextShape<T> = T extends string ? string : T extends (...args: infer A) => infer R ? (...args: A) => R\n  : { readonly [K in keyof T]: TextShape<T[K]> };\n/** The plural forms of a word; in English `few` equals `many`. */\nexport interface PluralForms { one: string; few: string; many: string }\n/** Plural category of `n` by its absolute value: the Ukrainian rule for 'uk'; for 'en' one for 1, else many. */\nexport function pluralCategory(n: number, language: 'uk' | 'en'): keyof PluralForms {\n  const a = Math.abs(n), last = a % 10, tail = a % 100;\n  if (language === 'en') return a === 1 ? 'one' : 'many';\n  return last === 1 && tail !== 11 ? 'one' : last >= 2 && last <= 4 && (tail < 12 || tail > 14) ? 'few' : 'many';\n}\n/** The form of `forms` that fits `n`. */\nexport function plural(n: number, forms: PluralForms, language: 'uk' | 'en'): string { return forms[pluralCategory(n, language)]; }\n/** Title and description of one element of a world. */\nexport interface WorldText { title: string; description: string }\n/** Overrides of one world's server texts, keyed as in its manifest. */\nexport interface WorldTexts { serverTitle: string; title: string; description: string; observations: Readonly<Record<string, WorldText>>;\n  actions: Readonly<Record<string, WorldText>>; levels: Readonly<Record<number, string>>; strategyDescriptions: Readonly<Record<TrainingStrategy, string>>;\n  items: Readonly<Record<string, WorldText>> }";

describe('TextShape', () => {
  // Red (yarn typecheck) when `TextShape<T> = T`: the literals would stay literals and `readonly` would be lost.
  it('L07 TextShape widens literals to string, keeps functions and nests', () => {
    interface Source { a: 'x'; f: (n: number) => string; o: { b: 'y' } }

    expectTypeOf<TextShape<Source>>().toEqualTypeOf<{ readonly a: string; readonly f: (n: number) => string; readonly o: { readonly b: string } }>();
    expectTypeOf<TextShape<Source>['a']>().toEqualTypeOf<string>();
    expectTypeOf<TextShape<Source>['f']>().toEqualTypeOf<(n: number) => string>();
    expectTypeOf<TextShape<Source>['o']['b']>().toEqualTypeOf<string>();
  });
});

describe('pluralCategory', () => {
  // Red when the 11-14 exception is dropped: 11, 12, 13, 14, 111, 112 would read `one` or `few`.
  it('P01 pluralCategory(n, uk): 1, 21, 101, -1 one; 2, 3, 4, 22, 104 few; 0, 5, 11, 12, 13, 14, 25, 111, 112 many', () => {
    for (const n of [1, 21, 101, -1]) expect(pluralCategory(n, 'uk'), String(n)).toBe('one');
    for (const n of [2, 3, 4, 22, 104]) expect(pluralCategory(n, 'uk'), String(n)).toBe('few');
    for (const n of [0, 5, 11, 12, 13, 14, 25, 111, 112]) expect(pluralCategory(n, 'uk'), String(n)).toBe('many');
  });

  // Red when the Ukrainian rule is used for English: 21 would read `one` and 2 `few`.
  it('P02 pluralCategory(n, en): 1 one; 0, 2, 11, 21 many', () => {
    expect(pluralCategory(1, 'en')).toBe('one');
    for (const n of [0, 2, 11, 21]) expect(pluralCategory(n, 'en'), String(n)).toBe('many');
  });
});

describe('plural and shape.ts', () => {
  const forms: PluralForms = { one: 'ONE', few: 'FEW', many: 'MANY' };

  // Red when `plural` ignores its `language` argument; or when `shape.ts` differs from the contract block (B, C and A must share one file).
  it('P03 plural picks the form by language; shape.ts equals the contract block of plan.md section 5', () => {
    expect(plural(5, forms, 'uk')).toBe('MANY');
    expect(plural(2, forms, 'uk')).toBe('FEW');
    expect(plural(2, forms, 'en')).toBe('MANY');
    expect(plural(1, forms, 'en')).toBe('ONE');

    expect(readFileSync(resolve(import.meta.dirname, 'shape.ts'), 'utf8').trimEnd()).toBe(CONTRACT);
  });
});
