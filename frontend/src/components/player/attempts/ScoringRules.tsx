import type { ReactElement } from 'react';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import type { ScoringRulesView } from '@/hooks/useAttemptPanel';

import styles from './ScoringRules.module.scss';

/** The scoring rules in words, from the numbers of the world; open before the first attempt. */
export function ScoringRules({ lines, open }: ScoringRulesView): ReactElement {
  return (
    <details className={styles.rules} open={open}>
      <summary className={styles.summary}>{T.RULES.TITLE}</summary>
      <ul className={styles.list}>
        {lines.map((line) => (
          <li key={line}>{line}</li>
        ))}
      </ul>
    </details>
  );
}
