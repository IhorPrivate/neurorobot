import type { ReactElement } from 'react';

import { RewardChart } from '@/components/board/RewardChart';
import { NetworkGraph } from '@/components/network/NetworkGraph';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import type { FinishedCurveView, TrainingDiffView } from '@/hooks/useTrainingPanel';
import type { OutcomeView } from '@/utils/trainingView';

import styles from './TrainingSummary.module.scss';

/** Props of `TrainingSummary`. */
export interface TrainingSummaryProps {
  outcome: OutcomeView;
  /** Before and after of a completed job; null for a job without a model. */
  diff: TrainingDiffView | null;
  /** Reward chart of the job; null when there is none to read. */
  curve?: FinishedCurveView | null;
}

/** Honest result of the last job: first and last quarter, no promise, and what changed in the weights. */
export function TrainingSummary({ outcome, diff, curve = null }: TrainingSummaryProps): ReactElement {
  return (
    <section className={styles.summary} aria-label={TRAINER_TEXTS.SUMMARY.HEADING}>
      <h3 className={styles.heading}>{TRAINER_TEXTS.SUMMARY.HEADING}</h3>
      <p className={styles.status} data-problem={outcome.problem} role={outcome.problem ? 'alert' : 'status'}>
        {outcome.statusText}
      </p>
      {outcome.rows.length > 0 && (
        <dl className={styles.rows}>
          {outcome.rows.map((row) => (
            <div key={row.label} className={styles.row}>
              <dt>{row.label}</dt>
              <dd>{row.value}</dd>
            </div>
          ))}
        </dl>
      )}
      {curve?.loading === true && <p>{TRAINER_TEXTS.TRAINING.CHART_LOADING}</p>}
      {curve?.points != null && <RewardChart points={curve.points} title={TRAINER_TEXTS.TRAINING.CHART_TITLE} />}
      {outcome.note !== null && (
        <p className={styles.note}>
          <strong>{outcome.note}.</strong> {outcome.noteText}
        </p>
      )}
      {diff !== null && (
        <div className={styles.diff}>
          <h4 className={styles.subheading}>{TRAINER_TEXTS.TRAINING.BEFORE_AFTER}</h4>
          {diff.loading && <p>{TRAINER_TEXTS.VERSIONS.LOADING_DIFF}</p>}
          {diff.summaryText !== null && <p>{diff.summaryText}</p>}
          {diff.graph !== null && (
            <NetworkGraph
              architecture={diff.graph.architecture}
              parameters={diff.graph.parameters}
              title={TRAINER_TEXTS.TRAINING.DIFF_GRAPH_TITLE}
              diff={diff.diff}
            />
          )}
        </div>
      )}
    </section>
  );
}
