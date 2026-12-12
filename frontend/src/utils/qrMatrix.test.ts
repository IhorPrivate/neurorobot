import { describe, expect, it } from 'vitest';

import { qrMatrix, qrPath, QR_QUIET_ZONE } from './qrMatrix';

describe('qrMatrix', () => {
  // Red when the matrix is empty or not a QR code (no finder patterns).
  it('T21 qrMatrix of a join link is square, odd, at least 21, with three dark finder corners, and deterministic', () => {
    const link = 'https://x/player/join?code=ABC234';
    const matrix = qrMatrix(link);
    const n = matrix.length;

    expect(n).toBeGreaterThanOrEqual(21);
    expect(n % 2).toBe(1);
    expect(matrix.every((row) => row.length === n)).toBe(true);
    expect(matrix[0]?.[0]).toBe(true);
    expect(matrix[0]?.[n - 1]).toBe(true);
    expect(matrix[n - 1]?.[0]).toBe(true);
    expect(matrix[n - 1]?.[n - 1]).toBe(false);
    expect(qrMatrix(link)).toEqual(matrix);
  });

  // Red when a run of dark modules is not written as one rectangle at the shifted position.
  it('T21b qrPath writes one rectangle per run of dark modules, shifted by the quiet zone; empty for no modules', () => {
    expect(qrPath([[true, true, false, true]])).toBe(`M${String(QR_QUIET_ZONE)} ${String(QR_QUIET_ZONE)}h2v1h-2zM${String(QR_QUIET_ZONE + 3)} ${String(QR_QUIET_ZONE)}h1v1h-1z`);
    expect(qrPath([[false]], 0)).toBe('');
    expect(qrPath([])).toBe('');
  });

  // Red when text that does not fit a QR code throws instead of giving an empty matrix.
  it('T21c qrMatrix of a text that does not fit gives an empty matrix', () => {
    expect(qrMatrix('x'.repeat(5000))).toEqual([]);
  });
});
