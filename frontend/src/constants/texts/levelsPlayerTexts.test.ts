import { describe, expect, it } from 'vitest';

import { SHELL_TEXTS as EN_SHELL } from './en/playerTexts';
import { UI_TEXTS as EN_UI } from './en/uiTexts';
import { SHELL_TEXTS as UK_SHELL } from './uk/playerTexts';
import { UI_TEXTS as UK_UI } from './uk/uiTexts';
import { WORLD_TEXTS } from './uk/worldTexts';

describe('texts of levels 3 to 5', () => {
  // Red when a text outgrows the room the layout was planned with, or the starter pack loses its number or its warning.
  it('U10 hints, map words and the starter pack stay within their limits in uk and en', () => {
    for (const [shell, ui, stem] of [[UK_SHELL, UK_UI, 'зон'], [EN_SHELL, EN_UI, 'zone']] as const) {
      expect(Object.keys(shell.LEVEL_HINTS)).toEqual(['3', '4', '5']);
      for (const hint of Object.values(shell.LEVEL_HINTS)) expect(hint.length, hint).toBeLessThanOrEqual(110);
      expect(ui.MAP.GOAL_ZONE.toLowerCase()).toContain(stem);
      expect(shell.LEVEL_HINTS[4].toLowerCase()).toContain(stem);
      const maps = [ui.MAP.SCORED_MAP, ui.MAP.PRACTICE_MAP(1), ui.MAP.PRACTICE_MAP(2)];
      for (const label of maps) expect(label.length, label).toBeLessThanOrEqual(12);
      expect(maps[1]).not.toBe(maps[2]);
      expect(maps[1]).toContain('1');
      expect(maps[2]).toContain('2');
      expect(ui.MAP.GOAL_ZONE.length).toBeLessThanOrEqual(24);
      expect(ui.MAP.MAPS.length).toBeLessThanOrEqual(24);
      expect(ui.MAP.PRACTICE_NOTE.length).toBeLessThanOrEqual(80);
    }
    const starter = WORLD_TEXTS.robotics?.items['train.starter'];
    const small = WORLD_TEXTS.robotics?.items['train.small'];
    expect(starter?.title.length).toBeLessThanOrEqual(24);
    expect(starter?.description.length).toBeLessThanOrEqual(100);
    expect(starter?.description).toContain('60');
    const warning = small?.description.split('. ').at(-1) ?? '';
    expect(warning).not.toBe('');
    expect(starter?.description.endsWith(warning)).toBe(true);
  });
});
