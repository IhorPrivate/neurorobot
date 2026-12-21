import { useState } from 'react';

import { GUIDE_ACTION_KEYS, GUIDE_SENSOR_DEMO, GUIDE_SENSOR_KEYS } from '@/constants/guide';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { SHELL_TEXTS } from '@/constants/playerTexts';
import type { GuideActionKey, GuideSensorKey } from '@/types/guide';
import type { WeightSign } from '@/types/network';
import { chosenAction, sensorScores } from '@/utils/guideWidgets';
import { formatSigned } from '@/utils/numberFormat';
import { weightSign } from '@/utils/weightStyle';

/** Score that fills a whole bar of the sensors widget. */
const FULL_BAR = 1.5;

/** One sensor toggle. */
export interface SensorToggleView {
  key: GuideSensorKey;
  label: string;
  on: boolean;
  onToggle: () => void;
}

/** One weight of an action, from one sensor. */
export interface SensorWeightView {
  sensor: GuideSensorKey;
  /** Signed, one decimal: `+0,9`. */
  text: string;
  sign: WeightSign;
  /** True when its sensor is on, so the weight counts. */
  active: boolean;
  /** Hidden text for screen readers: the sensor's name and whether it is on. */
  sensorText: string;
}

/** One action row: its score, its bar and whether the robot picks it. */
export interface ActionRowView {
  key: GuideActionKey;
  label: string;
  /** Signed, one decimal: `−0,9`. */
  scoreText: string;
  sign: WeightSign;
  /** CSS width of the bar, `0%`..`100%`. */
  barWidth: string;
  chosen: boolean;
  weights: readonly SensorWeightView[];
}

/** View model of `SensorsWidget`. */
export interface SensorsWidgetView {
  title: string;
  sensors: readonly SensorToggleView[];
  actions: readonly ActionRowView[];
  /** Text of the decision, `Робот обере: Ліворуч`. */
  resultText: string;
  scoreLabel: string;
  weightLabel: string;
}

const ALL_OFF: Readonly<Record<GuideSensorKey, boolean>> = { wall_ahead: false, goal_left: false, goal_right: false };

/** State of the sensors widget: three toggles, the score of every action and the chosen one; starts with all sensors off. */
export function useSensorsWidget(): SensorsWidgetView {
  const [on, setOn] = useState<Readonly<Record<GuideSensorKey, boolean>>>(ALL_OFF);
  const scores = sensorScores(on);
  const chosen = chosenAction(scores);
  const texts = GUIDE_TEXTS.SENSORS;
  return {
    title: texts.TITLE,
    sensors: GUIDE_SENSOR_KEYS.map((key) => ({
      key,
      label: texts.SENSOR[key],
      on: on[key],
      onToggle: () => {
        setOn((current) => ({ ...current, [key]: !current[key] }));
      },
    })),
    actions: GUIDE_ACTION_KEYS.map((key) => {
      const score = scores[key];
      return {
        key,
        label: texts.ACTION[key],
        scoreText: formatSigned(score, 1),
        sign: weightSign(score),
        barWidth: `${String(Math.round(Math.min(1, Math.abs(score) / FULL_BAR) * 100))}%`,
        chosen: key === chosen,
        weights: GUIDE_SENSOR_KEYS.map((sensor) => {
          const weight = GUIDE_SENSOR_DEMO[key].weights[sensor];
          return {
            sensor,
            text: formatSigned(weight, 1),
            sign: weightSign(weight),
            active: on[sensor],
            sensorText: `${texts.SENSOR[sensor]} (${on[sensor] ? SHELL_TEXTS.STATIC_CHECK.SENSOR_ON : SHELL_TEXTS.STATIC_CHECK.SENSOR_OFF}):`,
          };
        }),
      };
    }),
    resultText: texts.CHOSEN(texts.ACTION[chosen]),
    scoreLabel: texts.SCORE,
    weightLabel: texts.WEIGHT,
  };
}
