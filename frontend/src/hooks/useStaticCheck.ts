import { useCallback, useMemo, useState } from 'react';

import { PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import { useDecisionTrace } from '@/hooks/useDecisionTrace';
import { useWorld } from '@/hooks/useWorld';
import type { DecisionTraceResponse } from '@/types';

/** One sensor of the mini-lab with its current value. */
export interface StaticInput {
  key: string;
  title: string;
  value: number;
  min: number;
  max: number;
}

/** Result of `useStaticCheck`. */
export interface UseStaticCheckResult {
  /** In the order of `currentModel.architecture.observationKeys`. */
  inputs: StaticInput[];
  /** Flips a sensor between its minimum and its maximum. */
  toggle: (key: string) => void;
  check: () => void;
  trace: DecisionTraceResponse | null;
  loading: boolean;
  error: string | null;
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
  const [high, setHigh] = useState<ReadonlySet<string>>(new Set());
  const [asked, setAsked] = useState<number[] | null>(null);

  const keys = snapshot?.currentModel.architecture.observationKeys;
  const inputs = useMemo<StaticInput[]>(
    () =>
      (keys ?? []).flatMap((key) => {
        const info = world.world?.observations.find((observation) => observation.key === key);
        if (info === undefined) return [];
        return [{ key, title: info.title, min: info.min, max: info.max, value: high.has(key) ? info.max : info.min }];
      }),
    [keys, world.world, high],
  );

  const toggle = useCallback((key: string) => {
    setAsked(null);
    setHigh((previous) => {
      const next = new Set(previous);
      if (!next.delete(key)) next.add(key);
      return next;
    });
  }, []);

  const check = useCallback(() => {
    setAsked(inputs.map((input) => input.value));
  }, [inputs]);

  const { trace, loading, error } = useDecisionTrace(asked === null ? null : { observation: asked });
  const failed = asked !== null && !loading && trace === null;
  const text = failed ? (error === null ? SHELL_TEXTS.STATIC_CHECK.FAILED : PROBLEM_TEXTS[error.code]) : null;

  return { inputs, toggle, check, trace, loading, error: text };
}
