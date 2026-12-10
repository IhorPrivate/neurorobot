import { type ChangeEvent, useState } from 'react';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { useWorld } from '@/hooks/useWorld';
import type { WeightEditorProps } from '@/types/network';
import { edgeMath, mathLine, neuronMath } from '@/utils/contribution';
import { neuronKey, neuronTitle } from '@/utils/networkLayout';
import { formatPlain, formatSigned } from '@/utils/numberFormat';
import { weightSign } from '@/utils/weightStyle';

/** Range of an editable weight or bias. */
export const WEIGHT_MIN = -1;
/** Range of an editable weight or bias. */
export const WEIGHT_MAX = 1;

/** One labelled number of the math block. */
export interface MathRow {
  label: string;
  value: string;
}

/** View model of `WeightEditor`. */
export interface WeightEditorView {
  /** Heading: `Вес: A → B` or `Смещение: B`. */
  title: string;
  /** Current value with sign and two decimals. */
  valueText: string;
  /** Sign word of the current value, shown beside the number. */
  signText: string;
  savedText: string;
  rangeText: string;
  min: number;
  max: number;
  step: number;
  value: number;
  sliderDisabled: boolean;
  saveDisabled: boolean;
  discardDisabled: boolean;
  disabledReason: string | null;
  error: string | null;
  showMath: boolean;
  mathToggleText: string;
  /** Rows of the math block; empty without a trace. */
  mathRows: MathRow[];
  /** One line of the sum (bias editor), or null. */
  mathLine: string | null;
  /** True when the trace holds no data for this target. */
  noTrace: boolean;
  noTraceText: string;
  onSlide: (event: ChangeEvent<HTMLInputElement>) => void;
  onToggleMath: () => void;
}

const SIGN_TEXT = {
  positive: NETWORK_TEXTS.SIGN_POSITIVE,
  negative: NETWORK_TEXTS.SIGN_NEGATIVE,
  neutral: NETWORK_TEXTS.SIGN_NEUTRAL,
} as const;

/**
 * View model of `WeightEditor`: names, formatted values, range, math lines and the math toggle.
 *
 * @param props - props of the component
 */
export function useWeightEditorView(props: WeightEditorProps): WeightEditorView {
  const { architecture, target, savedValue, value, step, trace = null, dirty, pending = false } = props;
  const { disabledReason = null, error = null, onChange } = props;
  const { observationTitle, actionTitle } = useWorld();
  const [showMath, setShowMath] = useState(false);

  const title = neuronTitle({ observationTitle, actionTitle });
  const name = (layer: number, index: number): string => title(layer, index, neuronKey(architecture, layer, index));

  const heading =
    target.kind === 'weight'
      ? `${NETWORK_TEXTS.WEIGHT}: ${name(target.edge.layer, target.edge.from)} → ${name(target.edge.layer + 1, target.edge.to)}`
      : `${NETWORK_TEXTS.BIAS}: ${name(target.neuron.layer, target.neuron.index)}`;

  const rows: MathRow[] = [];
  let line: string | null = null;
  let noTrace = trace === null;
  if (trace !== null) {
    if (target.kind === 'weight') {
      const m = edgeMath(trace, target.edge);
      noTrace = m === null;
      if (m) {
        rows.push({ label: NETWORK_TEXTS.INPUT_SIGNAL, value: formatPlain(m.input, 2) });
        rows.push({ label: NETWORK_TEXTS.WEIGHT, value: formatSigned(value, 2) });
        rows.push({ label: NETWORK_TEXTS.CONTRIBUTION, value: formatSigned(m.input * value, 2) });
      }
    } else {
      const m = neuronMath(trace, target.neuron);
      noTrace = m === null;
      if (m) {
        const sum = m.weightedSum - m.bias + value;
        rows.push({ label: NETWORK_TEXTS.BIAS, value: formatSigned(value, 2) });
        rows.push({ label: NETWORK_TEXTS.WEIGHTED_SUM, value: formatSigned(sum, 2) });
        rows.push({ label: NETWORK_TEXTS.ACTIVATION, value: formatPlain(m.activation, 2) });
        line = mathLine(m.terms, value, sum);
      }
    }
  }

  const locked = disabledReason !== null || pending;
  return {
    title: heading,
    valueText: formatSigned(value, 2),
    signText: SIGN_TEXT[weightSign(value)],
    savedText: formatSigned(savedValue, 2),
    rangeText: `${NETWORK_TEXTS.RANGE}: ${formatSigned(WEIGHT_MIN, 2)} … ${formatSigned(WEIGHT_MAX, 2)}`,
    min: WEIGHT_MIN,
    max: WEIGHT_MAX,
    step,
    value,
    sliderDisabled: locked,
    saveDisabled: locked || !dirty,
    discardDisabled: pending || !dirty,
    disabledReason,
    error,
    showMath,
    mathToggleText: showMath ? NETWORK_TEXTS.HIDE_MATH : NETWORK_TEXTS.SHOW_MATH,
    mathRows: rows,
    mathLine: line,
    noTrace,
    noTraceText: NETWORK_TEXTS.NO_TRACE,
    onSlide: (event) => {
      const next = Number(event.target.value);
      if (Number.isFinite(next)) onChange(Math.min(WEIGHT_MAX, Math.max(WEIGHT_MIN, next)));
    },
    onToggleMath: () => {
      setShowMath((shown) => !shown);
    },
  };
}
