import type { ReactElement } from 'react';

import { NetworkGraph } from '@/components/network/NetworkGraph';
import { WeightEditor } from '@/components/network/WeightEditor';
import { BottomSheet } from '@/components/layout/BottomSheet';
import { StaticCheckView } from '@/components/player/lab/StaticCheckView';
import { CommandMessage } from '@/components/player/shell/CommandMessage';
import { TRAINER_TEXTS } from '@/constants/trainerTexts';
import { useTrainerLab } from '@/hooks/useTrainerLab';

import styles from './WeightLab.module.scss';

/** Manual weight editing: selectable network, bottom-sheet editor, static check with its math. */
export function WeightLab(): ReactElement {
  const lab = useTrainerLab();

  return (
    <section className={styles.lab} aria-labelledby="weight-lab-heading">
      <h2 id="weight-lab-heading" className={styles.heading}>
        {TRAINER_TEXTS.LAB.HEADING}
      </h2>
      {lab.architecture === null || lab.parameters === null ? (
        <p>{TRAINER_TEXTS.LAB.NO_MODEL}</p>
      ) : (
        <>
          <p className={styles.hint}>{TRAINER_TEXTS.LAB.HINT}</p>
          {lab.lockReason !== null && (
            <p className={styles.lock} role="note">
              {lab.lockReason}
            </p>
          )}
          <NetworkGraph
            architecture={lab.architecture}
            parameters={lab.parameters}
            title={TRAINER_TEXTS.LAB.GRAPH_TITLE}
            trace={lab.staticCheck.trace}
            selected={lab.selected}
            onSelect={lab.onSelect}
          />
          <p className={styles.draft} aria-live="polite">
            {lab.draftText}
          </p>
          <CommandMessage message={lab.message} />
          <StaticCheckView {...lab.staticCheck} />
          <BottomSheet open={lab.sheetOpen} title={TRAINER_TEXTS.LAB.SHEET_TITLE} onClose={lab.onCloseSheet}>
            {lab.editor !== null && <WeightEditor {...lab.editor} />}
          </BottomSheet>
        </>
      )}
    </section>
  );
}
