import { describe, expect, it } from 'vitest';

import { pupilJoinUrl } from './joinLink';

const SERVER_URL = 'https://neurorobot.test/player/join?code=ABC234';

describe('joinLink', () => {
  // Red when the URL is returned unchanged (no language) or built with a fixed language.
  it('J01 pupilJoinUrl adds lang=uk to the server URL; code, path and host stay', () => {
    const url = new URL(pupilJoinUrl(SERVER_URL));

    expect(pupilJoinUrl(SERVER_URL)).toBe(`${SERVER_URL}&lang=uk`);
    expect(url.host).toBe('neurorobot.test');
    expect(url.pathname).toBe('/player/join');
    expect(url.searchParams.get('code')).toBe('ABC234');
    expect(url.searchParams.get('lang')).toBe('uk');
  });
});
