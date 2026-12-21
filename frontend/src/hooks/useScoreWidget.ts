import { useState } from 'react';

import { ARCHITECT_TEXTS } from '@/constants/architectTexts';
import { GUIDE_SCORE_DEMO, GUIDE_SCORE_START } from '@/constants/guide';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { demoScore } from '@/utils/guideWidgets';
import { formatScore } from '@/utils/scoreFormat';

/** One stepper of the score widget. */
export interface ScoreStepperView {
  id: 'collisions' | 'steps';
  label: string;
  valueText: string;
  lessLabel: string;
  moreLabel: string;
  canLess: boolean;
  canMore: boolean;
  onLess: () => void;
  onMore: () => void;
}

/** One result bar of the score widget. */
export interface ScoreBarView {
  id: 'quality' | 'speed' | 'total';
  label: string;
  /** `88,0`. */
  valueText: string;
  /** CSS width of the bar, `0%`..`100%`. */
  width: string;
  testId: string;
}

/** View model of `ScoreWidget`. */
export interface ScoreWidgetView {
  title: string;
  steppers: readonly ScoreStepperView[];
  bars: readonly ScoreBarView[];
  formula: string;
}

/** State of the score widget: collisions and steps of a demo run and the three scores they give. */
export function useScoreWidget(): ScoreWidgetView {
  const [collisions, setCollisions] = useState<number>(GUIDE_SCORE_START.collisions);
  const [steps, setSteps] = useState<number>(GUIDE_SCORE_START.steps);
  const texts = GUIDE_TEXTS.SCORE;
  const result = ARCHITECT_TEXTS.RESULT;
  const { minSteps, maxSteps, maxCollisions } = GUIDE_SCORE_DEMO;
  const score = demoScore(collisions, steps);
  const bar = (id: ScoreBarView['id'], label: string, value: number): ScoreBarView => ({
    id,
    label,
    valueText: formatScore(value),
    width: `${String(Math.round(value))}%`,
    testId: `guide-score-${id}`,
  });
  return {
    title: texts.TITLE,
    steppers: [
      {
        id: 'collisions',
        label: texts.COLLISIONS,
        valueText: String(collisions),
        lessLabel: texts.STEPPER.collisions.less,
        moreLabel: texts.STEPPER.collisions.more,
        canLess: collisions > 0,
        canMore: collisions < maxCollisions,
        onLess: () => {
          setCollisions((c) => Math.max(0, c - 1));
        },
        onMore: () => {
          setCollisions((c) => Math.min(maxCollisions, c + 1));
        },
      },
      {
        id: 'steps',
        label: texts.STEPS,
        valueText: String(steps),
        lessLabel: texts.STEPPER.steps.less,
        moreLabel: texts.STEPPER.steps.more,
        canLess: steps > minSteps,
        canMore: steps < maxSteps,
        onLess: () => {
          setSteps((s) => Math.max(minSteps, s - 1));
        },
        onMore: () => {
          setSteps((s) => Math.min(maxSteps, s + 1));
        },
      },
    ],
    bars: [
      bar('quality', result.QUALITY, score.quality),
      bar('speed', result.SPEED, score.speed),
      bar('total', result.SCORE, score.total),
    ],
    formula: texts.FORMULA,
  };
}
