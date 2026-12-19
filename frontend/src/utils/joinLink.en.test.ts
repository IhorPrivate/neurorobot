import { describe, expect, it, vi } from 'vitest';

import { pupilJoinUrl } from './joinLink';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('joinLink in English', () => {
  // Red when the language is a constant `uk`: an English page would print a Ukrainian link.
  it('J01e pupilJoinUrl adds lang=en; code, path and host stay', () => {
    const url = new URL(pupilJoinUrl('https://neurorobot.test/player/join?code=ABC234'));

    expect(url.href).toBe('https://neurorobot.test/player/join?code=ABC234&lang=en');
  });
});
