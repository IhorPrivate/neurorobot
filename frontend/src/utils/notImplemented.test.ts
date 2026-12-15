import { describe, expect, it } from 'vitest';

import { FEATURE } from '@/constants/features';

import { notImplemented } from './notImplemented';

describe('notImplemented', () => {
  it('throws with the name of the branch that owns the stub', () => {
    expect(() => notImplemented(FEATURE.PLAYER_APP, 'argument')).toThrow('not implemented: feature/13-player-app');
  });
});
