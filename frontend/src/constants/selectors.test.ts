import { afterEach, describe, expect, it, vi } from 'vitest';

import { LESSON_PHASES } from './admin';
import { ADMIN_BOARD_TEXTS } from './adminBoardTexts';
import { ADMIN_TEXTS } from './adminTexts';
import { ARCHITECT_TEXTS } from './architectTexts';
import { NETWORK_TEXTS } from './networkTexts';
import { AVATAR_TEXTS, COMMAND_TEXTS, CURRENCY, LOCK, MODEL_ORIGIN_TEXTS, PROBLEM_TEXTS, SHELL_TEXTS, STAGE_TITLES } from './playerTexts';
import {
  SCREEN_ACCESS_RETRY_MS,
  SCREEN_FINAL_PAGE_SIZE,
  SCREEN_NOMINATION_LIMIT,
  SCREEN_PAGE_INTERVAL_MS,
  SCREEN_PAGE_SIZE,
  SCREEN_POLL_MS,
  SCREEN_SAFETY_REFRESH_MS,
  SCREEN_TEXTS,
  SCREEN_WINNERS_MAX,
} from './screenTexts';
import * as uk from './texts/uk/adminBoardTexts';
import * as ukAdmin from './texts/uk/adminTexts';
import * as ukArchitect from './texts/uk/architectTexts';
import * as ukNetwork from './texts/uk/networkTexts';
import * as ukPlayer from './texts/uk/playerTexts';
import * as ukScreen from './texts/uk/screenTexts';
import * as ukTrainer from './texts/uk/trainerTexts';
import * as ukUi from './texts/uk/uiTexts';
import { STRATEGY_NAMES, TRAINER_TEXTS, TRAINING_STATUS_TEXTS, WALLET_REASON_TEXTS } from './trainerTexts';
import { PLAYER_TABS, ROBOT_STATES, UI_TEXTS } from './uiTexts';

afterEach(() => {
  vi.doUnmock('@/utils/language');
  vi.resetModules();
});

describe('text selectors', () => {
  // Red when one selector picks the wrong dictionary (`const D = en` in `uiTexts.ts`): a Ukrainian page would show English.
  it('S01 default uk: each of the 20 text exports is the uk dictionary object; PLAYER_TABS ids and labels; the 8 SCREEN_* values unchanged', () => {
    expect(PROBLEM_TEXTS).toBe(ukPlayer.PROBLEM_TEXTS);
    expect(COMMAND_TEXTS).toBe(ukPlayer.COMMAND_TEXTS);
    expect(LOCK).toBe(ukPlayer.LOCK);
    expect(MODEL_ORIGIN_TEXTS).toBe(ukPlayer.MODEL_ORIGIN_TEXTS);
    expect(STAGE_TITLES).toBe(ukPlayer.STAGE_TITLES);
    expect(CURRENCY).toBe(ukPlayer.CURRENCY);
    expect(SHELL_TEXTS).toBe(ukPlayer.SHELL_TEXTS);
    expect(AVATAR_TEXTS).toBe(ukPlayer.AVATAR_TEXTS);
    expect(ARCHITECT_TEXTS).toBe(ukArchitect.ARCHITECT_TEXTS);
    expect(STRATEGY_NAMES).toBe(ukTrainer.STRATEGY_NAMES);
    expect(WALLET_REASON_TEXTS).toBe(ukTrainer.WALLET_REASON_TEXTS);
    expect(TRAINING_STATUS_TEXTS).toBe(ukTrainer.TRAINING_STATUS_TEXTS);
    expect(TRAINER_TEXTS).toBe(ukTrainer.TRAINER_TEXTS);
    expect(NETWORK_TEXTS).toBe(ukNetwork.NETWORK_TEXTS);
    expect(ADMIN_TEXTS).toBe(ukAdmin.ADMIN_TEXTS);
    expect(ADMIN_BOARD_TEXTS).toBe(uk.ADMIN_BOARD_TEXTS);
    expect(SCREEN_TEXTS).toBe(ukScreen.SCREEN_TEXTS);
    expect(ROBOT_STATES).toBe(ukUi.ROBOT_STATES);
    expect(UI_TEXTS).toBe(ukUi.UI_TEXTS);
    expect(PLAYER_TABS.map((tab) => tab.id)).toEqual(['map', 'brain', 'history']);
    expect(PLAYER_TABS.map((tab) => tab.label)).toEqual([ukUi.PLAYER_TAB_LABELS.map, ukUi.PLAYER_TAB_LABELS.brain, ukUi.PLAYER_TAB_LABELS.history]);

    expect([SCREEN_PAGE_SIZE, SCREEN_FINAL_PAGE_SIZE, SCREEN_NOMINATION_LIMIT, SCREEN_PAGE_INTERVAL_MS, SCREEN_POLL_MS, SCREEN_SAFETY_REFRESH_MS, SCREEN_WINNERS_MAX]).toEqual([10, 5, 5, 10_000, 30_000, 300_000, 6]);
    expect(SCREEN_ACCESS_RETRY_MS).toEqual([2000, 5000, 10_000, 30_000]);
  });

  // Red when a phase title is hard-coded in `admin.ts`: the timer would not follow the language.
  it('S03 LESSON_PHASES: minutes 0, 3, 8, 15, 19, 27; titles are ADMIN_TEXTS.TIMER.PHASES CONNECT..FINAL in order, in uk and in en', async () => {
    const phases = ADMIN_TEXTS.TIMER.PHASES;

    expect(LESSON_PHASES.map((phase) => phase.startMinute)).toEqual([0, 3, 8, 15, 19, 27]);
    expect(LESSON_PHASES.map((phase) => phase.title)).toEqual([phases.CONNECT, phases.INTRO, phases.STAGE_1, phases.REVIEW, phases.STAGE_2, phases.FINAL]);

    // English: the titles follow the dictionary of the page language, so a hard-coded Ukrainian title is caught.
    vi.resetModules();
    vi.doMock('@/utils/language', async (orig) => ({ ...(await orig<Record<string, unknown>>()), LANGUAGE: 'en', DECIMAL_SEPARATOR: '.' }));
    const en = await import('./admin');
    const enTexts = await import('./adminTexts');
    const enPhases = enTexts.ADMIN_TEXTS.TIMER.PHASES;
    expect(en.LESSON_PHASES.map((phase) => phase.title)).toEqual([enPhases.CONNECT, enPhases.INTRO, enPhases.STAGE_1, enPhases.REVIEW, enPhases.STAGE_2, enPhases.FINAL]);
    expect(enPhases.CONNECT).toBe('Joining');
  });
});
