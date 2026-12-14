import type { ReactElement } from 'react';

import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { NetworkGraph } from '@/components/network/NetworkGraph';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useModelVersionsPanel } from '@/hooks/useModelVersionsPanel';

import styles from './ModelVersionList.module.scss';

/** Versions of the own model: origin, the current mark, free rollback and compare with the current one. */
export function ModelVersionList(): ReactElement {
  const vm = useModelVersionsPanel();

  return (
    <section className={styles.versions} aria-labelledby="versions-heading">
      <h2 id="versions-heading" className={styles.heading}>
        {TRAINER_TEXTS.VERSIONS.HEADING}
      </h2>
      <p className={styles.note}>{TRAINER_TEXTS.VERSIONS.FREE}</p>
      {vm.loading && vm.rows.length === 0 && <p>{TRAINER_TEXTS.VERSIONS.LOADING}</p>}
      {!vm.loading && vm.rows.length === 0 && <p>{TRAINER_TEXTS.VERSIONS.EMPTY}</p>}
      <ul className={styles.list}>
        {vm.rows.map((row) => (
          <li key={row.id} className={styles.item} data-current={row.current}>
            <p className={styles.title}>
              {row.title}
              {row.current && <span className={styles.badge}> · {TRAINER_TEXTS.VERSIONS.CURRENT}</span>}
            </p>
            <p className={styles.detail}>
              {row.originText}; {row.detailText}
            </p>
            <div className={styles.actions}>
              {!row.current && (
                <PrimaryButton
                  variant="secondary"
                  onClick={row.onCompare}
                >
                  {row.comparing ? TRAINER_TEXTS.VERSIONS.HIDE_COMPARE : TRAINER_TEXTS.VERSIONS.COMPARE}
                </PrimaryButton>
              )}
              {!row.current && (
                <PrimaryButton onClick={row.onRollback} pending={vm.pending} disabledReason={row.rollbackReason}>
                  {TRAINER_TEXTS.VERSIONS.ROLLBACK}
                </PrimaryButton>
              )}
            </div>
            {row.comparing && vm.compare !== null && (
              <div className={styles.compare}>
                <h3 className={styles.subheading}>{TRAINER_TEXTS.VERSIONS.COMPARE_TITLE}</h3>
                {vm.compare.loading && <p>{TRAINER_TEXTS.VERSIONS.LOADING_DIFF}</p>}
                {vm.compare.errorText !== null && <p role="alert">{vm.compare.errorText}</p>}
                {vm.compare.summaryText !== null && <p>{vm.compare.summaryText}</p>}
                {vm.compare.graph !== null && (
                  <NetworkGraph
                    architecture={vm.compare.graph.architecture}
                    parameters={vm.compare.graph.parameters}
                    title={TRAINER_TEXTS.VERSIONS.COMPARE_GRAPH_TITLE}
                    diff={vm.compare.diff}
                  />
                )}
              </div>
            )}
          </li>
        ))}
      </ul>
      <CommandMessage message={vm.message} />
    </section>
  );
}
