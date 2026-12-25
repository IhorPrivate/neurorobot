import type { TrainingStrategy } from '@/types';
/** A dictionary value with every string literal widened to string; keys and function signatures kept. */
export type TextShape<T> = T extends string ? string : T extends (...args: infer A) => infer R ? (...args: A) => R
  : { readonly [K in keyof T]: TextShape<T[K]> };
/** The plural forms of a word; in English `few` equals `many`. */
export interface PluralForms { one: string; few: string; many: string }
/** Plural category of `n` by its absolute value: the Ukrainian rule for 'uk'; for 'en' one for 1, else many. */
export function pluralCategory(n: number, language: 'uk' | 'en'): keyof PluralForms {
  const a = Math.abs(n), last = a % 10, tail = a % 100;
  if (language === 'en') return a === 1 ? 'one' : 'many';
  return last === 1 && tail !== 11 ? 'one' : last >= 2 && last <= 4 && (tail < 12 || tail > 14) ? 'few' : 'many';
}
/** The form of `forms` that fits `n`. */
export function plural(n: number, forms: PluralForms, language: 'uk' | 'en'): string { return forms[pluralCategory(n, language)]; }
/** Title and description of one element of a world. */
export interface WorldText { title: string; description: string }
/** Overrides of one world's server texts, keyed as in its manifest. */
export interface WorldTexts { serverTitle: string; title: string; description: string; observations: Readonly<Record<string, WorldText>>;
  actions: Readonly<Record<string, WorldText>>; levels: Readonly<Record<number, string>>; strategyDescriptions: Readonly<Record<TrainingStrategy, string>>;
  items: Readonly<Record<string, WorldText>> }
