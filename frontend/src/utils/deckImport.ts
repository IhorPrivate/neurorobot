import { DECK_IMPORT_RETRY_MS } from '@/constants/screenTexts';

import { delay } from './commandRetry';

/**
 * Imports the class deck, trying again after each delay of `DECK_IMPORT_RETRY_MS`; rejects with the last failure.
 *
 * @param load - the dynamic import, given by the component because `utils` imports no component
 * @returns the imported module
 */
export async function importDeck<T>(load: () => Promise<T>): Promise<T> {
  for (let attempt = 0; ; attempt += 1) {
    try {
      return await load();
    } catch (failure: unknown) {
      const wait = DECK_IMPORT_RETRY_MS[attempt];
      if (wait === undefined) throw failure;
      await delay(wait);
    }
  }
}
