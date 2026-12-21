import { useState } from 'react';

import { GUIDE_TRAINING_DEMO } from '@/constants/guide';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { clampedItem } from '@/utils/guideDeck';
import { formatPercent } from '@/utils/scoreFormat';

/** Geometry of the chart, in its viewBox units (0 0 240 120). */
const CHART = { left: 24, step: 48, bottom: 104, height: 92 } as const;
/** Last pack of the demo. */
const MAX_PACKS = GUIDE_TRAINING_DEMO.successPercent.length - 1;

/** One point of the success curve. */
export interface TrainingPointView {
  /** Pack number, a stable key. */
  pack: number;
  x: number;
  y: number;
  /** True for the newest point. */
  last: boolean;
}

/** View model of `TrainingWidget`. */
export interface TrainingWidgetView {
  title: string;
  trainLabel: string;
  resetLabel: string;
  canTrain: boolean;
  canReset: boolean;
  onTrain: () => void;
  onReset: () => void;
  episodesText: string;
  successText: string;
  note: string;
  chartLabel: string;
  /** Packs trained so far; the key that replays the curve's draw. */
  packs: number;
  /** `points` of the curve's polyline. */
  points: string;
  dots: readonly TrainingPointView[];
  /** x of the packs still to train, drawn as empty marks on the base line. */
  slots: readonly number[];
  /** y of the 50 % guide line. */
  midY: number;
  /** Text of the 50 % guide line. */
  midLabel: string;
  baseY: number;
}

/** y of a success share on the chart. */
function yOf(percent: number): number {
  return CHART.bottom - (CHART.height * percent) / 100;
}

/** State of the training widget: each press trains one pack of 30 episodes, at most four; the curve has one dip. */
export function useTrainingWidget(): TrainingWidgetView {
  const [packs, setPacks] = useState(0);
  const texts = GUIDE_TEXTS.TRAINING;
  const shares = GUIDE_TRAINING_DEMO.successPercent.slice(0, packs + 1);
  const dots = shares.map((percent, pack) => ({
    pack,
    x: CHART.left + CHART.step * pack,
    y: yOf(percent),
    last: pack === packs,
  }));
  return {
    title: texts.TITLE,
    trainLabel: texts.TRAIN,
    resetLabel: texts.RESET,
    canTrain: packs < MAX_PACKS,
    canReset: packs > 0,
    onTrain: () => {
      setPacks((current) => Math.min(MAX_PACKS, current + 1));
    },
    onReset: () => {
      setPacks(0);
    },
    episodesText: texts.EPISODES(packs * GUIDE_TRAINING_DEMO.episodesPerPack),
    successText: texts.SUCCESS(clampedItem(GUIDE_TRAINING_DEMO.successPercent, packs).item),
    note: texts.NOTE,
    chartLabel: texts.CHART,
    packs,
    points: dots.map((dot) => `${String(dot.x)},${String(dot.y)}`).join(' '),
    dots,
    slots: GUIDE_TRAINING_DEMO.successPercent.slice(packs + 1).map((_, i) => CHART.left + CHART.step * (packs + 1 + i)),
    midY: yOf(50),
    midLabel: formatPercent(0.5),
    baseY: CHART.bottom,
  };
}
