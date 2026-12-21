import { describe, expect, it } from 'vitest';

import type { NeuroRobotEventType } from '@/types';

import { type EVENT, EVENT_TYPES } from './events';
import { adminInspectorPath, playerReplayPath, screenPath } from './routes';

/** Fails the type check when an event name of events.md is missing from `EVENT`. */
type MissingEventName = Exclude<NeuroRobotEventType, (typeof EVENT)[keyof typeof EVENT]>;
const everyEventIsNamed: MissingEventName extends never ? true : false = true;

describe('event names', () => {
  it('lists each of the twelve events of events.md once', () => {
    expect(everyEventIsNamed).toBe(true);
    expect(new Set(EVENT_TYPES).size).toBe(12);
    expect(EVENT_TYPES).toHaveLength(12);
  });
});

describe('route paths', () => {
  it('builds the paths of the parameterised routes', () => {
    expect(playerReplayPath('a1')).toBe('/player/history/a1');
    expect(adminInspectorPath('p1')).toBe('/admin/participants/p1');
    expect(screenPath('s1')).toBe('/screen/s1');
  });

  it('encodes a parameter that is not a plain id', () => {
    expect(playerReplayPath('a/b')).toBe('/player/history/a%2Fb');
  });

});
