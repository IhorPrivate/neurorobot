import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { pluralCategory } from '@/constants/texts/shape';
import type { ArchitectureOptionDto, ModelArchitecture } from '@/types';
import { LANGUAGE } from '@/utils/language';

/** One choice of the architecture chooser. */
export interface ArchitectureChoice {
  /** Stable id of the choice: the hidden layer sizes joined by `-`, `direct` for none. */
  key: string;
  sizes: number[];
  label: string;
  current: boolean;
}

/**
 * Stable id of a choice.
 *
 * @param sizes - hidden layer sizes
 * @returns `direct` for no hidden layer, otherwise the sizes joined by `-`
 */
export function architectureKey(sizes: readonly number[]): string {
  return sizes.length === 0 ? 'direct' : sizes.join('-');
}

/**
 * Hidden layer sizes of a model.
 *
 * @param architecture - the model's architecture
 * @returns the units of every hidden (dense) layer
 */
export function hiddenSizesOf(architecture: ModelArchitecture): number[] {
  return architecture.layers.filter((layer) => layer.kind === 'DENSE').map((layer) => layer.units);
}

/** The word "neuron" in the form that fits a count, by the plural rule of the interface language. */
function neurons(count: number): string {
  const category = pluralCategory(count, LANGUAGE);
  if (category === 'one') return T.ARCHITECT.NEURON_ONE;
  if (category === 'few') return T.ARCHITECT.NEURON_FEW;
  return T.ARCHITECT.NEURON_MANY;
}

/**
 * The choice in words.
 *
 * @param sizes - hidden layer sizes
 * @returns for example `Один скрытый слой: 3 нейрона`
 */
export function architectureLabel(sizes: readonly number[]): string {
  const [first, ...rest] = sizes;
  if (first === undefined) return T.ARCHITECT.DIRECT;
  if (rest.length === 0) return T.ARCHITECT.ONE_HIDDEN(`${String(first)} ${neurons(first)}`);
  const total = sizes.reduce((sum, size) => sum + size, 0);
  return T.ARCHITECT.MANY_HIDDEN(`${sizes.join(' + ')} ${neurons(total)}`);
}

/**
 * Choices of the chooser.
 *
 * @param options - architectures the level allows
 * @param current - hidden layer sizes of the current model
 * @returns one choice per option; the current one is marked
 */
export function architectureChoices(
  options: readonly ArchitectureOptionDto[],
  current: readonly number[],
): ArchitectureChoice[] {
  const currentKey = architectureKey(current);
  return options.map((option) => {
    const key = architectureKey(option.hiddenLayerSizes);
    return { key, sizes: option.hiddenLayerSizes, label: architectureLabel(option.hiddenLayerSizes), current: key === currentKey };
  });
}
