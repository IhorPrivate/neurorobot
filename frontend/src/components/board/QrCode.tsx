import { UI_TEXTS } from '@/constants/uiTexts';
import { QR_QUIET_ZONE, qrMatrix, qrPath } from '@/utils/qrMatrix';

import styles from './QrCode.module.scss';

/** Props of `QrCode`. */
export interface QrCodeProps {
  /** Text to encode, for example a join link. */
  value: string;
  /** Accessible name. */
  label: string;
  /** Side in CSS px; default 240. */
  size?: number;
}

/** QR code drawn as one SVG path with the hint text under it. */
export function QrCode({ value, label, size = 240 }: QrCodeProps) {
  const matrix = qrMatrix(value);
  const modules = matrix.length + 2 * QR_QUIET_ZONE;
  return (
    <figure className={styles.figure}>
      {matrix.length === 0 ? null : (
        <svg className={styles.code} width={size} height={size} viewBox={`0 0 ${String(modules)} ${String(modules)}`} role="img" aria-label={label} shapeRendering="crispEdges">
          <title>{label}</title>
          <rect className={styles.light} width={modules} height={modules} />
          <path className={styles.dark} d={qrPath(matrix)} />
        </svg>
      )}
      <figcaption className={styles.hint}>{UI_TEXTS.BOARD.QR_HINT}</figcaption>
    </figure>
  );
}
