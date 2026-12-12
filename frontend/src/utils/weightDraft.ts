import type { BiasChangeDto, ModelParameters, WeightChangeDto } from '@/types';
import type { WeightTarget } from '@/types/network';

/** Lowest and highest value of a weight or bias (the contract's range). */
export const WEIGHT_LIMITS = { min: -1, max: 1 } as const;

/** Values closer than this are the same value. */
const EPSILON = 1e-9;

/** Draft values are rounded to this many decimals, so slider floats stay readable. */
const DRAFT_SCALE = 1e6;

/** The body of one weights patch: the whole draft in one request. */
export interface WeightsPatch {
  changes: WeightChangeDto[];
  biasChanges: BiasChangeDto[];
}

/**
 * Stable key of a parameter in the draft: `w:{layer}:{from}:{to}` or `b:{layer}:{index}`.
 *
 * @param target - the weight or the bias
 */
export function parameterKey(target: WeightTarget): string {
  return target.kind === 'weight'
    ? `w:${String(target.edge.layer)}:${String(target.edge.from)}:${String(target.edge.to)}`
    : `b:${String(target.neuron.layer)}:${String(target.neuron.index)}`;
}

/**
 * Reads a draft key back into its parameter.
 *
 * @param key - a key made by `parameterKey`
 * @returns the target, or null for a key of another shape
 */
export function parseParameterKey(key: string): WeightTarget | null {
  const [kind, a, b, c] = key.split(':');
  const first = Number(a);
  const second = Number(b);
  if (kind === 'w' && c !== undefined) {
    const third = Number(c);
    if ([first, second, third].some((n) => !Number.isInteger(n))) return null;
    return { kind: 'weight', edge: { layer: first, from: second, to: third } };
  }
  if (kind === 'b' && c === undefined && [first, second].every((n) => Number.isInteger(n))) {
    return { kind: 'bias', neuron: { layer: first, index: second } };
  }
  return null;
}

/**
 * Value saved in the model for a parameter.
 *
 * @param parameters - parameters of the current model
 * @param target - the weight or the bias
 * @returns the value, or null when the parameter does not exist in this model
 */
export function savedValue(parameters: ModelParameters, target: WeightTarget): number | null {
  if (target.kind === 'weight') {
    const { layer, from, to } = target.edge;
    const tensor = parameters.weights[layer];
    if (tensor === undefined || from < 0 || to < 0 || from >= tensor.cols || to >= tensor.rows) return null;
    return tensor.values[to * tensor.cols + from] ?? null;
  }
  const { layer, index } = target.neuron;
  if (layer < 1) return null;
  return parameters.biases[layer - 1]?.[index] ?? null;
}

/**
 * Whether a parameter exists in the model.
 *
 * @param parameters - parameters of the current model
 * @param target - the weight or the bias
 */
export function isValidTarget(parameters: ModelParameters, target: WeightTarget): boolean {
  return savedValue(parameters, target) !== null;
}

/**
 * Same parameter?
 *
 * @param a - first target, or null
 * @param b - second target, or null
 */
export function isSameTarget(a: WeightTarget | null, b: WeightTarget | null): boolean {
  return a !== null && b !== null && parameterKey(a) === parameterKey(b);
}

/**
 * Keeps a value inside the allowed range.
 *
 * @param value - any number
 * @returns a number in -1..1; 0 for a non-finite input
 */
export function clampWeight(value: number): number {
  if (!Number.isFinite(value)) return 0;
  return Math.min(WEIGHT_LIMITS.max, Math.max(WEIGHT_LIMITS.min, Math.round(value * DRAFT_SCALE) / DRAFT_SCALE));
}

/**
 * Returns a new draft with one value set; a value equal to the saved one removes the entry,
 * so `dirty` is exactly "something differs from the model".
 *
 * @param draft - the current draft
 * @param parameters - parameters of the current model
 * @param target - the edited parameter
 * @param value - the new value
 */
export function setDraftValue(
  draft: ReadonlyMap<string, number>,
  parameters: ModelParameters,
  target: WeightTarget,
  value: number,
): Map<string, number> {
  const next = new Map(draft);
  const saved = savedValue(parameters, target);
  if (saved === null) return next;
  const key = parameterKey(target);
  const clamped = clampWeight(value);
  if (Math.abs(clamped - saved) < EPSILON) next.delete(key);
  else next.set(key, clamped);
  return next;
}

/**
 * Parameters with the draft laid over them, for drawing the network as it would become.
 *
 * @param parameters - parameters of the current model
 * @param draft - values not committed yet
 * @returns a copy; the input is not changed
 */
export function applyDraft(parameters: ModelParameters, draft: ReadonlyMap<string, number>): ModelParameters {
  if (draft.size === 0) return parameters;
  const weights = parameters.weights.map((tensor) => ({ ...tensor, values: [...tensor.values] }));
  const biases = parameters.biases.map((row) => [...row]);
  for (const [key, value] of draft) {
    const target = parseParameterKey(key);
    if (target === null) continue;
    if (target.kind === 'weight') {
      const tensor = weights[target.edge.layer];
      if (tensor !== undefined) tensor.values[target.edge.to * tensor.cols + target.edge.from] = value;
    } else {
      const row = biases[target.neuron.layer - 1];
      if (row !== undefined) row[target.neuron.index] = value;
    }
  }
  return { ...parameters, weights, biases };
}

/**
 * Builds the request body of the whole draft; `BiasChangeDto.layer` is the neuron layer minus one.
 *
 * @param draft - values not committed yet
 */
export function buildPatch(draft: ReadonlyMap<string, number>): WeightsPatch {
  const changes: WeightChangeDto[] = [];
  const biasChanges: BiasChangeDto[] = [];
  for (const [key, value] of draft) {
    const target = parseParameterKey(key);
    if (target === null) continue;
    if (target.kind === 'weight') {
      changes.push({ layer: target.edge.layer, to: target.edge.to, from: target.edge.from, value });
    } else {
      biasChanges.push({ layer: target.neuron.layer - 1, index: target.neuron.index, value });
    }
  }
  return { changes, biasChanges };
}
