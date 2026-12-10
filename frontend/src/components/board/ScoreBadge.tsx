import { formatScore } from '@/utils/scoreFormat';

import styles from './ScoreBadge.module.scss';

/** Props of `ScoreBadge`. */
export interface ScoreBadgeProps {
  /** Score; null shows a dash. */
  value: number | null;
  label: string;
  /** Default `m`. */
  size?: 'm' | 'l';
}

/** A score with its name; the value is text, so it never depends on colour. */
export function ScoreBadge({ value, label, size = 'm' }: ScoreBadgeProps) {
  return (
    <span className={styles.badge} data-size={size}>
      <span className={styles.value}>{formatScore(value)}</span>
      <span className={styles.label}>{label}</span>
    </span>
  );
}
