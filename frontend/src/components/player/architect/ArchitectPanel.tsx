import type { ReactElement } from 'react';

import { NetworkGraph } from '@/components/network/NetworkGraph';
import { StaticCheckView } from '@/components/player/lab/StaticCheckView';
import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { useArchitectPanel } from '@/hooks/useArchitectPanel';

import styles from './ArchitectPanel.module.scss';
import { ArchitectureChooser } from './ArchitectureChooser';

/** Level 1: the current network (read-only), the architecture chooser and the static check. */
export function ArchitectPanel(): ReactElement {
  const view = useArchitectPanel();
  return (
    <section className={styles.panel} aria-label={T.ARCHITECT.TITLE}>
      <h2 className={styles.title}>{T.ARCHITECT.TITLE}</h2>
      {view.graph === null ? null : (
        <NetworkGraph
          architecture={view.graph.architecture}
          parameters={view.graph.parameters}
          title={view.graph.title}
          trace={view.graph.trace}
        />
      )}
      <ArchitectureChooser view={view.chooser} />
      <StaticCheckView {...view.staticCheck} />
    </section>
  );
}
