import { describe, expect, it } from 'vitest';

import { adminTopic, PLAYER_QUEUE, screenTopic, sessionTopic } from './realtimeClient';

describe('destinations of events.md', () => {
  const sessionId = '0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90';

  it('builds the session, admin and screen topics of a session', () => {
    expect(sessionTopic(sessionId)).toBe(`/topic/session.${sessionId}`);
    expect(adminTopic(sessionId)).toBe(`/topic/admin.${sessionId}`);
    expect(screenTopic(sessionId)).toBe(`/topic/screen.${sessionId}`);
  });

  it("names the participant's own queue", () => {
    expect(PLAYER_QUEUE).toBe('/user/queue/player');
  });
});
