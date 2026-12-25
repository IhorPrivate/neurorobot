import { describe, expect, it } from 'vitest';

import { LEVELS } from '@/test/worldContract';

import * as enBoard from './en/adminBoardTexts';
import * as enAdmin from './en/adminTexts';
import * as enScreen from './en/screenTexts';
import * as ukBoard from './uk/adminBoardTexts';
import * as ukAdmin from './uk/adminTexts';
import * as ukScreen from './uk/screenTexts';
import { WORLD_TEXTS } from './uk/worldTexts';

const LANGUAGES = [
  {
    admin: ukAdmin.ADMIN_TEXTS,
    board: ukBoard.ADMIN_BOARD_TEXTS,
    screen: ukScreen.SCREEN_TEXTS,
    trainer: 'Тренер',
    unlock: 'Відкрити етап 2 — Тренер',
    title: 'Відкрити етап 2?',
    passed: 'Пройшли етап 1',
    final: 'Фінал',
    stages: { 1: 'Етап 1 — Архітектор', 2: 'Етап 2 — Тренер', 3: 'Етап 3 — Навігатор', 4: 'Етап 4 — Слідопит', 5: 'Етап 5 — Мандрівник' },
  },
  {
    admin: enAdmin.ADMIN_TEXTS,
    board: enBoard.ADMIN_BOARD_TEXTS,
    screen: enScreen.SCREEN_TEXTS,
    trainer: 'Trainer',
    unlock: 'Open stage 2 — Trainer',
    title: 'Open stage 2?',
    passed: 'Passed stage 1',
    final: 'Final',
    stages: { 1: 'Stage 1 — Architect', 2: 'Stage 2 — Trainer', 3: 'Stage 3 — Navigator', 4: 'Stage 4 — Pathfinder', 5: 'Stage 5 — Traveller' },
  },
] as const;

describe('texts of the five stages', () => {
  // Red when a stage name, a fixed form or a length bound of the teacher's pages and the projector changes.
  it('U06 the glossary of the teacher’s pages and the projector, uk and en', () => {
    for (const lang of LANGUAGES) {
      const { admin, board, screen } = lang;
      expect.soft(admin.CONTROLS.UNLOCK(2, lang.trainer)).toBe(lang.unlock);
      expect.soft(admin.CONFIRM.UNLOCK_TITLE(2)).toBe(lang.title);
      expect.soft(board.ANALYTICS.STAGE_SUCCESS(1)).toBe(lang.passed);
      expect.soft(screen.STAGES).toEqual(lang.stages);
      for (const levels of [1, 2, 3, 4, 5]) {
        const label = screen.FINAL(levels);
        expect.soft(label.startsWith(lang.final)).toBe(true);
        expect.soft(label).toContain(String(levels));
        expect.soft(label.length).toBeLessThanOrEqual(24);
      }
      expect.soft(admin.CONFIRM.UNLOCK_TEXT.length).toBeLessThanOrEqual(170);
      expect.soft(admin.PANEL.DURATION.length, admin.PANEL.DURATION).toBeLessThanOrEqual(60);
      expect.soft(admin.PANEL.DURATION).toContain('30');
      expect.soft(admin.CONTROLS).not.toHaveProperty('ONLY_STAGE_1');
      expect.soft(board.ANALYTICS).not.toHaveProperty('STAGE1_SUCCESS');
      expect.soft(board.ANALYTICS).not.toHaveProperty('STAGE2_SUCCESS');
      expect.soft(Object.keys(screen.STAGES)).toHaveLength(LEVELS.length);
    }
    // The projector repeats the level names: they are those of the manifest (en) and of the world dictionary (uk).
    for (const { number, name } of LEVELS) {
      const n = number as keyof typeof ukScreen.SCREEN_TEXTS.STAGES;
      const ukName = WORLD_TEXTS.robotics?.levels[number];
      expect.soft(ukName, `uk name of level ${String(number)}`).toBeDefined();
      expect.soft(ukScreen.SCREEN_TEXTS.STAGES[n].endsWith(String(ukName)), ukScreen.SCREEN_TEXTS.STAGES[n]).toBe(true);
      expect.soft(enScreen.SCREEN_TEXTS.STAGES[n].endsWith(name), enScreen.SCREEN_TEXTS.STAGES[n]).toBe(true);
    }
  });
});
