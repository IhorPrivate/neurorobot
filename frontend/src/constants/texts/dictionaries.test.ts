import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { describe, expect, it } from 'vitest';

import * as enAdmin from './en/adminTexts';
import * as enAdminBoard from './en/adminBoardTexts';
import * as enArchitect from './en/architectTexts';
import * as enNetwork from './en/networkTexts';
import * as enPlayer from './en/playerTexts';
import * as enScreen from './en/screenTexts';
import * as enTrainer from './en/trainerTexts';
import * as enUi from './en/uiTexts';
import * as ukAdmin from './uk/adminTexts';
import * as ukAdminBoard from './uk/adminBoardTexts';
import * as ukArchitect from './uk/architectTexts';
import * as ukNetwork from './uk/networkTexts';
import * as ukPlayer from './uk/playerTexts';
import * as ukScreen from './uk/screenTexts';
import * as ukTrainer from './uk/trainerTexts';
import * as ukUi from './uk/uiTexts';
import { WORLD_TEXTS } from './uk/worldTexts';

type Dictionary = Record<string, unknown>;
type Pair = readonly [name: string, uk: Dictionary, en: Dictionary];

const MODULES: readonly Pair[] = [
  ['playerTexts', ukPlayer, enPlayer],
  ['architectTexts', ukArchitect, enArchitect],
  ['trainerTexts', ukTrainer, enTrainer],
  ['networkTexts', ukNetwork, enNetwork],
  ['adminTexts', ukAdmin, enAdmin],
  ['adminBoardTexts', ukAdminBoard, enAdminBoard],
  ['screenTexts', ukScreen, enScreen],
  ['uiTexts', ukUi, enUi],
];
const PUPIL_FACING = ['playerTexts', 'architectTexts', 'trainerTexts', 'networkTexts', 'uiTexts', 'screenTexts'];

/** Every leaf of a dictionary: its path and its kind (`string`, or `function/<length>`). */
function leaves(value: unknown, path: string, out = new Map<string, string>()): Map<string, string> {
  if (typeof value === 'string') out.set(path, 'string');
  else if (typeof value === 'function') out.set(path, `function/${String(value.length)}`);
  else if (typeof value === 'object' && value !== null) {
    for (const key of Object.keys(value).sort()) leaves(value[key as keyof typeof value], `${path}.${key}`, out);
  } else out.set(path, typeof value);
  return out;
}

/** Leaves of every export of a module, keyed `export.path`. */
function leavesOf(dictionary: Dictionary): Map<string, string> {
  const out = new Map<string, string>();
  for (const name of Object.keys(dictionary).sort()) leaves(dictionary[name], name, out);
  return out;
}

/** Argument kinds of every function of the dictionaries; a new function without an entry fails D02. */
type Kind = 'n' | 'nn' | 's' | 'ss' | 'sss' | 'ns' | 'sn' | 'snn' | 'pn' | 'pct' | 'sizes' | 'strs';
const SIGNATURES: Readonly<Record<string, Kind>> = {
  'ADMIN_BOARD_TEXTS.TABLE.STAGE': 'n',
  'ADMIN_BOARD_TEXTS.TABLE.ATTEMPTS': 'nn',
  'ADMIN_BOARD_TEXTS.INSPECTOR.REVISION': 'n',
  'ADMIN_BOARD_TEXTS.INSPECTOR.STAGE': 'n',
  'ADMIN_BOARD_TEXTS.INSPECTOR.HIDDEN': 'sizes',
  'ADMIN_BOARD_TEXTS.INSPECTOR.LIVE_STEPS': 'n',
  'ADMIN_BOARD_TEXTS.LEADERBOARD.PLACE': 'n',
  'ADMIN_BOARD_TEXTS.ANALYTICS.STAGE_SUCCESS': 'n',
  'ADMIN_TEXTS.CONTROLS.UNLOCK': 'ns',
  'ADMIN_TEXTS.CONFIRM.UNLOCK_TITLE': 'n',
  'SCREEN_TEXTS.FINAL': 'n',
  'UI_TEXTS.MAP.PRACTICE_MAP': 'n',
  'ADMIN_TEXTS.PANEL.LEVELS': 'strs',
  'ADMIN_TEXTS.PANEL.STATUS_ACTIVE': 's',
  'ADMIN_TEXTS.PROBLEM.RATE_LIMITED': 'n',
  'ARCHITECT_TEXTS.ATTEMPT.START_LEFT': 'n',
  'ARCHITECT_TEXTS.ATTEMPT.STEP': 'n',
  'ARCHITECT_TEXTS.ATTEMPT.LAST_ACTION': 's',
  'ARCHITECT_TEXTS.ATTEMPT.NUMBER': 'n',
  'ARCHITECT_TEXTS.ATTEMPT.MAP_TITLE': 's',
  'ARCHITECT_TEXTS.RULES.QUALITY': 'sss',
  'ARCHITECT_TEXTS.RULES.SPEED': 'n',
  'ARCHITECT_TEXTS.RULES.COMBINED': 'ss',
  'ARCHITECT_TEXTS.RULES.BEST': 'n',
  'ARCHITECT_TEXTS.RESULT.COINS': 'n',
  'ARCHITECT_TEXTS.RESULT.BONUSES': 'n',
  'ARCHITECT_TEXTS.ARCHITECT.ONE_HIDDEN': 's',
  'ARCHITECT_TEXTS.ARCHITECT.MANY_HIDDEN': 's',
  'ARCHITECT_TEXTS.HISTORY.OPEN_LABEL': 's',
  'ARCHITECT_TEXTS.REPLAY.MAP_TITLE': 'n',
  'ARCHITECT_TEXTS.REPLAY.MODEL': 'ns',
  'ARCHITECT_TEXTS.REPLAY.ACTION': 's',
  'ARCHITECT_TEXTS.REPLAY.MISTAKES': 'n',
  'ARCHITECT_TEXTS.REPLAY.MATH_GRAPH_TITLE': 'n',
  'COMMAND_TEXTS.RATE_LIMITED': 'n',
  'SHELL_TEXTS.JOIN.SESSION_LINE': 'snn',
  'SHELL_TEXTS.JOIN.CONTINUE_LINE': 's',
  'SHELL_TEXTS.LOBBY.ROBOT_LINE': 's',
  'SHELL_TEXTS.HEADER.ATTEMPTS': 'nn',
  'SHELL_TEXTS.HEADER.LEVEL': 's',
  'SHELL_TEXTS.FINAL.STAGE_SCORE': 's',
  'SHELL_TEXTS.FINAL.PLACE': 'pn',
  'SHELL_TEXTS.FINAL.PERCENT': 'pct',
  'SHELL_TEXTS.FINAL.LEARNED_UP': 'nn',
  'SCREEN_TEXTS.HEAD_COUNT': 'n',
  'SCREEN_TEXTS.PAGE': 'nn',
  'SCREEN_TEXTS.PLACE': 'n',
  'TRAINER_TEXTS.LAB.DRAFT': 'n',
  'TRAINER_TEXTS.TRAINING.EPISODES_IN_PACK': 'n',
  'TRAINER_TEXTS.TRAINING.EPISODES': 'nn',
  'TRAINER_TEXTS.TRAINING.PERCENT': 'n',
  'TRAINER_TEXTS.TRAINING.FAILED': 'n',
  'TRAINER_TEXTS.TRAINING.CANCELLED': 'n',
  'TRAINER_TEXTS.TRAINING.CHANGED': 'n',
  'TRAINER_TEXTS.TRAINING.STOPPED_EARLY': 'nn',
  'TRAINER_TEXTS.VERSIONS.REVISION': 'n',
  'TRAINER_TEXTS.VERSIONS.HIDDEN': 'sizes',
  'TRAINER_TEXTS.VERSIONS.INPUTS': 'n',
  'TRAINER_TEXTS.WALLET.BALANCE': 'n',
  'TRAINER_TEXTS.WALLET.AFTER': 'n',
  'TRAINER_TEXTS.COMMON.POINTS': 'n',
  'UI_TEXTS.REPLAY.STEP': 'nn',
};
const SAMPLES: Readonly<Record<Kind, ReadonlyArray<readonly unknown[]>>> = {
  n: [[0], [1], [2], [5], [21]],
  nn: [[0, 1], [2, 5], [21, 21]],
  s: [['x']],
  ss: [['x', 'x']],
  sss: [['x', 'x', 'x']],
  ns: [[1, 'x'], [21, 'x']],
  sn: [['x', 1]],
  snn: [['x', 0, 1], ['x', 21, 5]],
  pn: [[null, 5], [3, 5]],
  pct: [[null], [0], [37]],
  sizes: [[[]], [[3]], [[3, 2]]],
  strs: [[[]], [['x', 'y']]],
};

/** Calls every function of a dictionary with its samples; returns `path -> results`. */
function callAll(dictionary: Dictionary): Map<string, string[]> {
  const out = new Map<string, string[]>();
  for (const [path, kind] of leavesOf(dictionary)) {
    if (!kind.startsWith('function')) continue;
    const signature = SIGNATURES[path];
    if (signature === undefined) throw new Error(`no sample signature for ${path}`);
    let fn: unknown = dictionary;
    for (const key of path.split('.')) fn = (fn as Dictionary)[key];
    out.set(path, SAMPLES[signature].map((args) => (fn as (...a: unknown[]) => string)(...args)));
  }
  return out;
}

/** The value at a dotted path of a module. */
function at(dictionary: Dictionary, path: string): unknown {
  return path.split('.').reduce<unknown>((value, key) => (value as Dictionary)[key], dictionary);
}

describe('dictionaries', () => {
  // Red when a key is missing in one language: the deep key paths, export names and leaf kinds must agree.
  it.each(MODULES)('D01 %s: uk and en export the same names, the same deep key paths and the same leaf kinds', (_name, uk, en) => {
    expect(Object.keys(en).sort()).toEqual(Object.keys(uk).sort());
    const ukLeaves = leavesOf(uk);
    const enLeaves = leavesOf(en);

    expect([...enLeaves.keys()]).toEqual([...ukLeaves.keys()]);
    expect([...enLeaves.entries()]).toEqual([...ukLeaves.entries()]);
  });

  // Red when a text is empty or a function builds `undefined`, `NaN` or an unreplaced `{n}`; `PLACE`, `HIDDEN` and `PERCENT` are called on both branches.
  it.each(MODULES.flatMap(([name, uk, en]) => [[`${name} uk`, uk], [`${name} en`, en]] as const))('D02 %s: no empty string, every function returns a clean non-empty string', (_label, dictionary) => {
    for (const [path, kind] of leavesOf(dictionary)) {
      if (kind === 'string') expect((at(dictionary, path) as string).trim(), path).not.toBe('');
    }
    for (const [path, results] of callAll(dictionary)) {
      for (const text of results) {
        expect(text.trim(), path).not.toBe('');
        expect(text, path).not.toMatch(/undefined|NaN|[{}]/);
      }
    }
  });

  // Red when the Ukrainian plural forms are swapped (`few` and `many`): 2 would read `2 очок`.
  it('D04 plural texts: uk POINTS 1/2/5/11/21 and EPISODES_IN_PACK 1/2/30; en POINTS 1/2 and EPISODES_IN_PACK 30', () => {
    const uk = ukTrainer.TRAINER_TEXTS;
    const en = enTrainer.TRAINER_TEXTS;

    expect([1, 2, 5, 11, 21].map((n) => uk.COMMON.POINTS(n))).toEqual(['1 очко', '2 очки', '5 очок', '11 очок', '21 очко']);
    expect([1, 2, 30].map((n) => uk.TRAINING.EPISODES_IN_PACK(n))).toEqual(['1 епізод', '2 епізоди', '30 епізодів']);
    expect(en.COMMON.POINTS(1)).toBe('1 point');
    expect(en.COMMON.POINTS(2)).toBe('2 points');
    expect(en.TRAINING.EPISODES_IN_PACK(30)).toBe('30 episodes');
  });

  // Red when `PERCENT(null)` shows `0 %`: a pupil without a training would read a number that does not exist.
  it.each([['uk', ukPlayer], ['en', enPlayer]] as const)('D05 %s: PERCENT(37) contains "37 %%", PERCENT(0) "0 %%", PERCENT(null) no digit', (_language, dictionary) => {
    const { PERCENT } = dictionary.SHELL_TEXTS.FINAL;

    expect(PERCENT(37)).toContain('37 %');
    expect(PERCENT(0)).toContain('0 %');
    expect(PERCENT(null)).not.toMatch(/\d/);
  });

  // Red when a glossary term drifts in one language (for example `Reward hunter` instead of `Reward seeker`).
  it.each([
    ['uk', ukPlayer, ukTrainer, ukArchitect, ukAdmin, ukAdminBoard, ukScreen, ukUi],
    ['en', enPlayer, enTrainer, enArchitect, enAdmin, enAdminBoard, enScreen, enUi],
  ] as const)('D06 %s: the glossary of plan.md section 4', (language, player, trainer, architect, admin, board, _screen, ui) => {
    const g = language === 'uk'
      ? {
          stages: { 1: 'Архітектор', 2: 'Тренер', 3: 'Навігатор', 4: 'Слідопит', 5: 'Мандрівник' },
          strategies: { EXPLORER: 'Дослідник', CAUTIOUS: 'Обережний', REWARD_SEEKER: 'Шукач винагород' },
          currency: 'Очки розвитку', join: 'Приєднатися', attempts: 'Залікові запуски', start: 'Запустити залік',
          controls: { START: 'Почати', PAUSE: 'Пауза для всіх', RESUME: 'Продовжити', FINISH: 'Завершити заняття', CANCEL: 'Скасувати заняття' },
          tabs: { map: 'Карта', brain: 'Мозок', history: 'Історія' },
          mistake: 'Нейромережа спробувала інший маршрут',
        }
      : {
          stages: { 1: 'Architect', 2: 'Trainer', 3: 'Navigator', 4: 'Pathfinder', 5: 'Traveller' },
          strategies: { EXPLORER: 'Explorer', CAUTIOUS: 'Cautious', REWARD_SEEKER: 'Reward seeker' },
          currency: 'Development points', join: 'Join', attempts: 'Scored runs', start: 'Start scored run',
          controls: { START: 'Start', PAUSE: 'Pause for everyone', RESUME: 'Resume', FINISH: 'Finish lesson', CANCEL: 'Cancel lesson' },
          tabs: { map: 'Map', brain: 'Brain', history: 'History' },
          mistake: 'The neural network tried another route',
        };

    expect(player.STAGE_TITLES).toEqual(g.stages);
    if (language === 'uk') expect(WORLD_TEXTS.robotics?.levels).toEqual(player.STAGE_TITLES);
    expect(trainer.STRATEGY_NAMES).toEqual(g.strategies);
    expect(board.ADMIN_BOARD_TEXTS.STRATEGY).toEqual(trainer.STRATEGY_NAMES);
    expect(player.CURRENCY).toBe(g.currency);
    expect(player.SHELL_TEXTS.JOIN.SUBMIT).toBe(g.join);
    expect(player.SHELL_TEXTS.HEADER.ATTEMPTS_LABEL).toBe(g.attempts);
    expect(architect.ARCHITECT_TEXTS.ATTEMPT.START).toBe(g.start);
    expect({ ...admin.ADMIN_TEXTS.CONTROLS }).toMatchObject(g.controls);
    expect(ui.PLAYER_TAB_LABELS).toEqual(g.tabs);
    expect(ui.ROBOT_STATES.MISTAKE).toBe(g.mistake);
  });

  // Red when a punishing word enters a pupil-facing text (spec 14.2), for example `You failed` as the MISTAKE state.
  it.each(MODULES.filter(([name]) => PUPIL_FACING.includes(name)).flatMap(([name, uk, en]) => [[`${name} uk`, uk, /програ(в|ла|ли|єш)|поразк|провал/i], [`${name} en`, en, /\byou (lost|lose)\b|game over|\bfail(ed|ure)?\b/i]] as const))(
    'D07 %s: no punishing tone',
    (_label, dictionary, pattern) => {
      const texts = [...leavesOf(dictionary)].filter(([, kind]) => kind === 'string').map(([path]) => [path, at(dictionary, path) as string] as const);
      for (const [path, results] of callAll(dictionary)) for (const text of results) texts.push([path, text]);

      for (const [path, text] of texts) expect(text, path).not.toMatch(pattern);
    },
  );

  // Red when a key of the manifest has no Ukrainian text (for example `bonus_side` deleted): the pupil would read the English server text.
  it('X04 uk WORLD_TEXTS.robotics has every observation, action, level, strategy and item key of robotics-world-v1.md, and serverTitle equals its title', () => {
    const markdown = readFileSync(resolve(import.meta.dirname, '../../../../docs/contracts/robotics-world-v1.md'), 'utf8');
    const json = /```json\n([\s\S]*?)```/.exec(markdown)?.[1];
    if (json === undefined) throw new Error('no JSON block in robotics-world-v1.md');
    const manifest = JSON.parse(json) as {
      title: string;
      observations: Array<{ key: string }>;
      actions: Array<{ key: string }>;
      levels: Array<{ stageNo: number }>;
      strategies: Array<{ strategy: string }>;
      upgrades: Array<{ key: string }>;
    };
    const robotics = WORLD_TEXTS.robotics;
    if (robotics === undefined) throw new Error('no robotics texts');

    expect(robotics.serverTitle).toBe(manifest.title);
    expect(Object.keys(robotics.observations).sort()).toEqual(manifest.observations.map((o) => o.key).sort());
    expect(Object.keys(robotics.actions).sort()).toEqual(manifest.actions.map((a) => a.key).sort());
    expect(Object.keys(robotics.levels).sort()).toEqual(manifest.levels.map((l) => String(l.stageNo)).sort());
    expect(Object.keys(robotics.strategyDescriptions).sort()).toEqual(manifest.strategies.map((s) => s.strategy).sort());
    expect(Object.keys(robotics.items).sort()).toEqual(manifest.upgrades.map((u) => u.key).sort());
  });
});
