import { useCallback, useMemo, useState } from 'react';

import { PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useDecisionTrace } from '@/hooks/useDecisionTrace';
import { useWorld } from '@/hooks/useWorld';
import type { DecisionTraceResponse } from '@/types';
import { formatSigned } from '@/utils/numberFormat';

/** One sensor of the mini-lab with its current value. */
export interface StaticInput {
  key: string;
  title: string;
  value: number;
  min: number;
  max: number;
  /**
   * The values to choose from for a signed sensor (`min < 0`, e.g. `bonus_side` -1 / 0 / 1);
   * null for an on/off sensor, which `toggle` flips.
   */
  choices: Array<{ value: number; label: string }> | null;
}

/** Result of `useStaticCheck`. */
export interface UseStaticCheckResult {
  /** In the order of `currentModel.architecture.observationKeys`. */
  inputs: StaticInput[];
  /** Flips an on/off sensor between "off" (0 when its range holds 0, else its minimum) and its maximum. */
  toggle: (key: string) => void;
  /** Sets a sensor to one of its `choices`. */
  choose: (key: string, value: number) => void;
  check: () => void;
  trace: DecisionTraceResponse | null;
  loading: boolean;
  error: string | null;
}

/** "Off" of a sensor: 0 when its range holds 0 (`bonus_side`: no bonus), else its minimum (R1-06). */
function offValue(min: number, max: number): number {
  return min <= 0 && max >= 0 ? 0 : min;
}

/**
 * The mini-lab (specification 8.2): the pupil sets sensors and sees the real forward pass of the
 * current model. The check is asked only on the button; changing a sensor clears the result.
 *
 * @returns the sensors, the actions and the result of the last check
 */
export function useStaticCheck(): UseStaticCheckResult {
  const { snapshot } = usePlayerContext();
  const world = useWorld();
  const [chosen, setChosen] = useState<ReadonlyMap<string, number>>(new Map());
  const [asked, setAsked] = useState<number[] | null>(null);

  const keys = snapshot?.currentModel.architecture.observationKeys;
  const inputs = useMemo<StaticInput[]>(
    () =>
      (keys ?? []).flatMap((key) => {
        const info = world.world?.observations.find((observation) => observation.key === key);
        if (info === undefined) return [];
        const off = offValue(info.min, info.max);
        const choices =
          info.min < 0 ? [info.min, off, info.max].map((value) => ({ value, label: formatSigned(value, 0) })) : null;
        return [{ key, title: info.title, min: info.min, max: info.max, value: chosen.get(key) ?? off, choices }];
      }),
    [keys, world.world, chosen],
  );

  const choose = useCallback((key: string, value: number) => {
    setAsked(null);
    setChosen((previous) => new Map(previous).set(key, value));
  }, []);

  const toggle = useCallback(
    (key: string) => {
      const input = inputs.find((candidate) => candidate.key === key);
      if (input === undefined) return;
      choose(key, input.value === input.max ? offValue(input.min, input.max) : input.max);
    },
    [inputs, choose],
  );

  const check = useCallback(() => {
    setAsked(inputs.map((input) => input.value));
  }, [inputs]);

  const { trace, loading, error } = useDecisionTrace(asked === null ? null : { observation: asked });
  const failed = asked !== null && !loading && trace === null;
  const text = failed ? (error === null ? SHELL_TEXTS.STATIC_CHECK.FAILED : PROBLEM_TEXTS[error.code]) : null;

  return { inputs, toggle, choose, check, trace, loading, error: text };
}
