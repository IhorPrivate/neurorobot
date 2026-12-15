import { describe, expect, it, vi } from 'vitest';

import { ADMIN_BOARD_TEXTS } from './adminBoardTexts';
import { ADMIN_TEXTS } from './adminTexts';
import { ARCHITECT_TEXTS } from './architectTexts';
import { NETWORK_TEXTS } from './networkTexts';
import { AVATAR_TEXTS, COMMAND_TEXTS, CURRENCY, LOCK, MODEL_ORIGIN_TEXTS, PROBLEM_TEXTS, SHELL_TEXTS, STAGE_TITLES } from './playerTexts';
import { SCREEN_TEXTS } from './screenTexts';
import * as en from './texts/en/adminBoardTexts';
import * as enAdmin from './texts/en/adminTexts';
import * as enArchitect from './texts/en/architectTexts';
import * as enNetwork from './texts/en/networkTexts';
import * as enPlayer from './texts/en/playerTexts';
import * as enScreen from './texts/en/screenTexts';
import * as enTrainer from './texts/en/trainerTexts';
import * as enUi from './texts/en/uiTexts';
import { STRATEGY_NAMES, TRAINER_TEXTS, TRAINING_STATUS_TEXTS, WALLET_REASON_TEXTS } from './trainerTexts';
import { PLAYER_TABS, ROBOT_STATES, UI_TEXTS } from './uiTexts';
import { WORLD_TEXTS } from './worldTexts';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('text selectors', () => {
  // Red when one selector keeps the Ukrainian dictionary (`const D = uk` in a selector): an English page would show Ukrainian.
  it('S02 English: each of the 20 text exports is the en dictionary object; WORLD_TEXTS is empty; PLAYER_TABS ids and labels; the 8 SCREEN_* values unchanged', () => {
    expect(PROBLEM_TEXTS).toBe(enPlayer.PROBLEM_TEXTS);
    expect(COMMAND_TEXTS).toBe(enPlayer.COMMAND_TEXTS);
    expect(LOCK).toBe(enPlayer.LOCK);
    expect(MODEL_ORIGIN_TEXTS).toBe(enPlayer.MODEL_ORIGIN_TEXTS);
    expect(STAGE_TITLES).toBe(enPlayer.STAGE_TITLES);
    expect(CURRENCY).toBe(enPlayer.CURRENCY);
    expect(SHELL_TEXTS).toBe(enPlayer.SHELL_TEXTS);
    expect(AVATAR_TEXTS).toBe(enPlayer.AVATAR_TEXTS);
    expect(ARCHITECT_TEXTS).toBe(enArchitect.ARCHITECT_TEXTS);
    expect(STRATEGY_NAMES).toBe(enTrainer.STRATEGY_NAMES);
    expect(WALLET_REASON_TEXTS).toBe(enTrainer.WALLET_REASON_TEXTS);
    expect(TRAINING_STATUS_TEXTS).toBe(enTrainer.TRAINING_STATUS_TEXTS);
    expect(TRAINER_TEXTS).toBe(enTrainer.TRAINER_TEXTS);
    expect(NETWORK_TEXTS).toBe(enNetwork.NETWORK_TEXTS);
    expect(ADMIN_TEXTS).toBe(enAdmin.ADMIN_TEXTS);
    expect(ADMIN_BOARD_TEXTS).toBe(en.ADMIN_BOARD_TEXTS);
    expect(SCREEN_TEXTS).toBe(enScreen.SCREEN_TEXTS);
    expect(ROBOT_STATES).toBe(enUi.ROBOT_STATES);
    expect(UI_TEXTS).toBe(enUi.UI_TEXTS);
    expect(WORLD_TEXTS).toEqual({});
    expect(PLAYER_TABS.map((tab) => tab.id)).toEqual(['map', 'brain', 'history']);
    expect(PLAYER_TABS.map((tab) => tab.label)).toEqual([enUi.PLAYER_TAB_LABELS.map, enUi.PLAYER_TAB_LABELS.brain, enUi.PLAYER_TAB_LABELS.history]);

  });
});
