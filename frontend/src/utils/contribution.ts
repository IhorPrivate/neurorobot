import type { Activation, DecisionTraceResponse, TraceEdgeDto } from '@/types';
import type { EdgeRef, NeuronRef } from '@/types/network';

import { DECIMAL_SEPARATOR } from './language';
import { idKey } from './networkLayout';
import { formatPlain, formatSigned } from './numberFormat';

/** One term `input x weight` of a neuron's sum. */
export interface ContributionTerm {
  input: number;
  weight: number;
  contribution: number;
}

/** The arithmetic of one neuron in the trace. */
export interface NeuronMath {
  terms: ContributionTerm[];
  bias: number;
  weightedSum: number;
  activation: number;
}

function term(edge: TraceEdgeDto): ContributionTerm {
  return { input: edge.input, weight: edge.weight, contribution: edge.contribution };
}

/**
 * The trace row of one edge, or null when the trace does not hold it.
 *
 * @param trace - decision trace
 * @param edge - the weight
 */
export function edgeMath(trace: DecisionTraceResponse, edge: EdgeRef): ContributionTerm | null {
  const found = trace.edges.find((e) => e.layer === edge.layer && e.from === edge.from && e.to === edge.to);
  return found ? term(found) : null;
}

/**
 * Terms, bias, sum and activation of one neuron, or null when the trace does not hold it.
 *
 * @param trace - decision trace
 * @param neuron - the neuron (`layer` >= 1)
 */
export function neuronMath(trace: DecisionTraceResponse, neuron: NeuronRef): NeuronMath | null {
  const row = trace.layers.find((l) => l.index === neuron.layer)?.neurons.find((n) => n.index === neuron.index);
  if (!row) return null;
  const terms = trace.edges
    .filter((e) => e.layer === neuron.layer - 1 && e.to === neuron.index)
    .sort((a, b) => a.from - b.from)
    .map(term);
  return { terms, bias: row.bias, weightedSum: row.weightedSum, activation: row.activation };
}

/**
 * The activation function of a layer applied to a weighted sum (the backend's forward pass).
 *
 * @param fn - activation of the layer
 * @param sum - weighted sum
 */
export function activate(fn: Activation, sum: number): number {
  switch (fn) {
    case 'LINEAR':
      return sum;
    case 'TANH':
      return Math.tanh(sum);
    case 'RELU':
      return Math.max(0, sum);
  }
}

function compact(value: number, separator: string): string {
  const text = formatPlain(value, 2, separator);
  if (!text.includes(separator)) return text;
  const at = text.lastIndexOf(separator);
  const tail = text.slice(at + 1).replace(/0+$/, '');
  return tail === '' ? text.slice(0, at) : `${text.slice(0, at)}${separator}${tail}`;
}

/**
 * One line of the sum: `1 × (+0,70) + 1 × (−0,50) = +0,20`; a bias that shows as 0,00 is left out.
 *
 * @param terms - the terms of the neuron
 * @param bias - the neuron's bias
 * @param sum - the weighted sum
 * @param separator - decimal separator, default that of the interface language
 */
export function mathLine(
  terms: readonly ContributionTerm[],
  bias: number,
  sum: number,
  separator: string = DECIMAL_SEPARATOR,
): string {
  const parts = terms.map((t) => `${compact(t.input, separator)} × (${formatSigned(t.weight, 2, separator)})`);
  if (formatSigned(bias, 2, separator) !== formatSigned(0, 2, separator)) parts.push(`(${formatSigned(bias, 2, separator)})`);
  return `${parts.join(' + ')} = ${formatSigned(sum, 2, separator)}`;
}

/**
 * The edges with the largest absolute contribution into each target neuron.
 *
 * @param trace - decision trace
 * @param perNeuron - how many edges to keep per target neuron
 */
export function topContributions(trace: DecisionTraceResponse, perNeuron: number): EdgeRef[] {
  const groups = new Map<string, TraceEdgeDto[]>();
  for (const edge of trace.edges) {
    const key = idKey(edge.layer, edge.to);
    groups.set(key, [...(groups.get(key) ?? []), edge]);
  }
  const result: EdgeRef[] = [];
  for (const group of groups.values()) {
    group
      .sort((a, b) => Math.abs(b.contribution) - Math.abs(a.contribution) || a.from - b.from)
      .slice(0, perNeuron)
      .forEach((e) => result.push({ layer: e.layer, from: e.from, to: e.to }));
  }
  return result;
}
