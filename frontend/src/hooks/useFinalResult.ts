import { SHELL_TEXTS } from '@/constants/playerTexts';
import { usePlayerContext } from '@/context/PlayerContext';
import type { CtaDto, PlayerSnapshot, TrainingSummaryDto } from '@/types';
import { stageTitle } from '@/utils/playerScreen';
import { levelsRun } from '@/utils/sessionLevels';

/** Result of one level in the final view. */
export interface FinalStageRow {
  stageNo: number;
  title: string;
  quality: number | null;
  speed: number | null;
  combined: number | null;
}

/** A place in a rating, already worded. */
export interface FinalPlace {
  label: string;
  text: string;
}

/** View model of the final view. */
export interface UseFinalResultResult {
  cancelled: boolean;
  stages: FinalStageRow[];
  overall: number | null;
  places: FinalPlace[];
  /** Honest line about the training; null when the pupil did not train. */
  learned: string | null;
  cta: CtaDto | null;
}

/**
 * The honest line about what training did, from the first and the last quarter of its episodes.
 *
 * @param summary - summary of the last training job, or null
 */
export function learnedLine(summary: TrainingSummaryDto | null): string | null {
  if (summary === null) return null;
  const { firstQuarterSuccessRate: first, lastQuarterSuccessRate: last } = summary;
  if (first === null || last === null) return SHELL_TEXTS.FINAL.LEARNED_FLAT;
  if (last > first) return SHELL_TEXTS.FINAL.LEARNED_UP(Math.round(first * 100), Math.round(last * 100));
  return SHELL_TEXTS.FINAL.LEARNED_FLAT;
}

/**
 * The success rate of the pupil's last training as a whole percent; shown instead of the places when no run succeeded.
 *
 * @param snapshot - the player snapshot, or null
 * @returns the rounded percent; null when there is no snapshot, no training or no episode yet
 */
export function noSuccessPercent(snapshot: PlayerSnapshot | null): number | null {
  const rate = snapshot?.lastTraining?.summary.successRate ?? null;
  return rate === null ? null : Math.round(100 * rate);
}

/**
 * The pupil's result at the end of the session (or a cancelled one).
 *
 * @returns scores, places, the training line and the one call to action
 */
export function useFinalResult(): UseFinalResultResult {
  const { snapshot } = usePlayerContext();
  const cta = snapshot?.world.cta ?? null;
  const standing = snapshot?.scores.finalStanding ?? null;
  const count = standing?.participantCount ?? 0;
  const levels = snapshot === null ? 0 : levelsRun(snapshot.session.status, snapshot.session.stage);
  const stages = Array.from({ length: levels }, (_, index): FinalStageRow => {
    const stageNo = index + 1;
    const score = snapshot?.scores.stages.find((item) => item.stageNo === stageNo);
    return {
      stageNo,
      title: stageTitle(stageNo),
      quality: score?.quality ?? null,
      speed: score?.speed ?? null,
      combined: score?.combined ?? null,
    };
  });
  const scored = (snapshot?.scores.stages.length ?? 0) > 0;
  let places: FinalPlace[] = [];
  if (standing !== null && scored) {
    places = [
      { label: SHELL_TEXTS.FINAL.PLACE_OVERALL, text: SHELL_TEXTS.FINAL.PLACE(standing.overallPosition, count) },
      { label: SHELL_TEXTS.FINAL.PLACE_QUALITY, text: SHELL_TEXTS.FINAL.PLACE(standing.qualityPosition, count) },
      { label: SHELL_TEXTS.FINAL.PLACE_SPEED, text: SHELL_TEXTS.FINAL.PLACE(standing.speedPosition, count) },
    ];
  } else if (standing !== null) {
    places = [{ label: SHELL_TEXTS.FINAL.PERCENT_LABEL, text: SHELL_TEXTS.FINAL.PERCENT(noSuccessPercent(snapshot)) }];
  }
  return {
    cancelled: snapshot?.session.status === 'CANCELLED',
    stages,
    overall: snapshot?.scores.overallScore ?? null,
    places,
    learned: learnedLine(snapshot?.lastTraining?.summary ?? null),
    cta: cta !== null && /^https?:\/\//i.test(cta.url) ? cta : null,
  };
}
