import { afterEach, describe, expect, it, vi } from 'vitest';

import { DECK_IMPORT_RETRY_MS } from '@/constants/screenTexts';

import { importDeck } from './deckImport';

afterEach(() => {
  vi.useRealTimers();
});

describe('importDeck', () => {
  // Red when the import is not repeated (a blip blanks the projector) or the gaps are not those of DECK_IMPORT_RETRY_MS.
  it('F37 importDeck needs no delay for a success, waits 500 then 1500 ms between three tries and rejects with the last failure', async () => {
    vi.useFakeTimers();
    expect(DECK_IMPORT_RETRY_MS).toEqual([500, 1500]);
    const module = { deck: 'the module' };

    const first = vi.fn(() => Promise.resolve(module));
    await expect(importDeck(first)).resolves.toBe(module);
    expect(first).toHaveBeenCalledTimes(1);

    const flaky = vi.fn().mockRejectedValueOnce(new Error('a')).mockRejectedValueOnce(new Error('b')).mockResolvedValueOnce(module);
    const result = importDeck(flaky);
    await vi.advanceTimersByTimeAsync(0);
    expect(flaky).toHaveBeenCalledTimes(1);
    await vi.advanceTimersByTimeAsync(499);
    expect(flaky).toHaveBeenCalledTimes(1);
    await vi.advanceTimersByTimeAsync(1);
    expect(flaky).toHaveBeenCalledTimes(2);
    await vi.advanceTimersByTimeAsync(1499);
    expect(flaky).toHaveBeenCalledTimes(2);
    await vi.advanceTimersByTimeAsync(1);
    expect(flaky).toHaveBeenCalledTimes(3);
    await expect(result).resolves.toBe(module);

    const failing = vi.fn().mockRejectedValueOnce(new Error('1')).mockRejectedValueOnce(new Error('2')).mockRejectedValueOnce(new Error('3'));
    const rejected = importDeck(failing);
    const outcome = expect(rejected).rejects.toThrow('3');
    await vi.advanceTimersByTimeAsync(500 + 1500);
    await outcome;
    expect(failing).toHaveBeenCalledTimes(3);
  });
});
