import type { ReactElement } from 'react';

import { NetworkGraph } from '@/components/network/NetworkGraph';
import type { UseInspectorPageResult } from '@/hooks/useInspectorPage';

import styles from './InspectorModel.module.scss';

type ReadyView = Extract<UseInspectorPageResult, { kind: 'ready' }>;

/** Props of `InspectorModel`. */
export interface InspectorModelProps {
  model: ReadyView['model'];
}

/** Read-only drawing of the participant's current model with the weight diff, and the version list. */
export function InspectorModel({ model }: InspectorModelProps): ReactElement {
  return (
    <section className={styles.section} aria-label={model.title}>
      <h2 className={styles.title}>{model.title}</h2>
      <NetworkGraph architecture={model.architecture} parameters={model.parameters} title={model.graphTitle} diff={model.diff} />
      {model.diffNote === null ? null : <p className={styles.note}>{model.diffNote}</p>}
      <h3 className={styles.subtitle}>{model.versionsTitle}</h3>
      {model.resetVisible ? (
        <button type="button" className={styles.button} onClick={model.onResetCompare}>
          {model.resetLabel}
        </button>
      ) : null}
      <ul className={styles.versions}>
        {model.versions.map((version) => (
          <li key={version.id} className={styles.version} data-current={version.current}>
            <span className={styles.label}>{version.label}</span>
            <span className={styles.meta}>
              {version.origin} · {version.stage} · {version.hidden}
            </span>
            {version.current ? (
              <span className={styles.badge}>{model.currentLabel}</span>
            ) : (
              <button type="button" className={styles.button} onClick={version.onCompare} aria-pressed={version.comparing}>
                {version.comparing ? model.comparedLabel : model.compareLabel}
              </button>
            )}
          </li>
        ))}
      </ul>
    </section>
  );
}
