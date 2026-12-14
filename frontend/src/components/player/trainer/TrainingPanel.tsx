import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { RewardChart } from '@/components/board/RewardChart';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useTrainingPanel } from '@/hooks/useTrainingPanel';

import { StrategyPicker } from './StrategyPicker';
import { TrainingSummary } from './TrainingSummary';
import styles from './TrainingPanel.module.scss';

/** Training at stages 1 and 2: pack, strategy, start, progress with the reward chart, honest result. */
export function TrainingPanel(): ReactElement {
  const vm = useTrainingPanel();

  return (
    <section className={styles.panel} aria-labelledby="training-heading">
      <h2 id="training-heading" className={styles.heading}>
        {TRAINER_TEXTS.TRAINING.HEADING}
      </h2>

      {vm.progress !== null ? (
        <div className={styles.progress} aria-live="polite">
          <p className={styles.status}>{vm.progress.paused ? TRAINER_TEXTS.TRAINING.PAUSED : vm.progress.statusText}</p>
          <p>{vm.progress.episodesText}</p>
          <progress
            className={styles.bar}
            value={vm.progress.percent}
            max={100}
            aria-label={vm.progress.episodesText}
          />
          <p className={styles.percent}>{vm.progress.percentText}</p>
          <RewardChart points={vm.chartPoints} title={TRAINER_TEXTS.TRAINING.CHART_TITLE} />
        </div>
      ) : (
        <>
          {vm.packs.length === 0 ? (
            <p>{TRAINER_TEXTS.TRAINING.NO_PACKS}</p>
          ) : (
            <fieldset className={styles.packs}>
              <legend className={styles.legend}>{TRAINER_TEXTS.TRAINING.PACKS}</legend>
              {vm.packs.map((pack) => (
                <label key={pack.key} className={styles.pack} data-selected={pack.selected}>
                  <input
                    type="radio"
                    name="training-pack"
                    checked={pack.selected}
                    disabled={pack.disabledReason !== null}
                    onChange={() => {
                      vm.onPickPack(pack.key);
                    }}
                  />
                  <span className={styles.text}>
                    <span className={styles.title}>
                      {pack.title}: {pack.episodesText}, {pack.priceText}
                    </span>
                    <span className={styles.description}>{pack.description}</span>
                    {pack.disabledReason !== null && <span className={styles.description}>{pack.disabledReason}</span>}
                  </span>
                </label>
              ))}
            </fieldset>
          )}
          <StrategyPicker strategies={vm.strategies} onPick={vm.onPickStrategy} />
        </>
      )}

      <PrimaryButton onClick={vm.onStart} pending={vm.pending} disabledReason={vm.startReason}>
        {TRAINER_TEXTS.TRAINING.START}
      </PrimaryButton>
      <CommandMessage message={vm.message} />
      {vm.outcome !== null && <TrainingSummary outcome={vm.outcome} diff={vm.diff} curve={vm.curve} />}
    </section>
  );
}
