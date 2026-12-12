import qrcode from 'qrcode-generator';

/** Empty modules around the code that scanners need. */
export const QR_QUIET_ZONE = 4;

/**
 * Builds the QR code of a text with error correction level M.
 *
 * @param text - the text to encode
 * @returns rows of modules, true for a dark one; empty when the text does not fit a QR code
 */
export function qrMatrix(text: string): boolean[][] {
  try {
    const code = qrcode(0, 'M');
    code.addData(text);
    code.make();
    const count = code.getModuleCount();
    return Array.from({ length: count }, (_row, r) => Array.from({ length: count }, (_cell, c) => code.isDark(r, c)));
  } catch {
    return [];
  }
}

/**
 * SVG path of the dark modules, one rectangle per run of dark modules in a row.
 *
 * @param matrix - rows of modules
 * @param margin - modules of empty space added on each side
 * @returns the `d` attribute; empty for an empty matrix
 */
export function qrPath(matrix: ReadonlyArray<readonly boolean[]>, margin: number = QR_QUIET_ZONE): string {
  const parts: string[] = [];
  matrix.forEach((row, r) => {
    let c = 0;
    while (c < row.length) {
      if (row[c] !== true) {
        c += 1;
        continue;
      }
      const from = c;
      while (row[c] === true) c += 1;
      parts.push(`M${String(from + margin)} ${String(r + margin)}h${String(c - from)}v1h${String(from - c)}z`);
    }
  });
  return parts.join('');
}
