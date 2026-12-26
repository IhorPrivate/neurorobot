import { describe, expect, it } from 'vitest';

import { WORLD_TEXTS as UK } from '@/constants/texts/uk/worldTexts';
import { aLevelsWorld } from '@/test/levelsFixtures';
import { aPlayerWorld, aShopItem } from '@/test/playerBuilders';
import { aWorldSummary } from '@/test/adminBuilders';
import type { WorldViewDto } from '@/types';

import { localizeShopItems, localizeWorldSummary, localizeWorldTitle, localizeWorldView } from './worldTexts';

const OBSERVATION_KEYS = ['wall_ahead', 'goal_ahead', 'goal_left', 'goal_right', 'hazard_ahead', 'bonus_side'];
const ACTION_KEYS = ['MOVE_FORWARD', 'MOVE_LEFT', 'MOVE_RIGHT'];
const robotics = (): WorldViewDto => {
  const base = aPlayerWorld();
  return {
    ...base,
    worldKey: 'robotics',
    title: 'Robotics',
    description: 'The robot looks for the way.',
    observations: [...OBSERVATION_KEYS, 'extra_sensor'].map((key) => ({ key, title: `${key} (en)`, description: `${key} text`, min: 0, max: 1, base: true })),
    actions: ACTION_KEYS.map((key) => ({ key, title: `${key} (en)`, description: `${key} text` })),
    levels: base.levels.map((level) => ({ ...level, name: `Level ${String(level.stageNo)}` })),
    strategies: [
      { strategy: 'EXPLORER', title: 'Explorer', description: 'en explorer' },
      { strategy: 'CAUTIOUS', title: 'Cautious', description: 'en cautious' },
      { strategy: 'REWARD_SEEKER', title: 'Reward seeker', description: 'en reward' },
    ],
  };
};
const TEXTS = UK.robotics;
if (TEXTS === undefined) throw new Error('no robotics texts');

describe('worldTexts', () => {
  // Red when observations are returned unchanged: the sensors would keep their English names.
  it('X01 localizeWorldView replaces title, description, every observation, action, level name and strategy description; an unknown key keeps the server text; an unknown world is returned equal; the input is not mutated', () => {
    const world = robotics();
    const before = structuredClone(world);

    const result = localizeWorldView(world, UK);

    expect(result.title).toBe(TEXTS.title);
    expect(result.description).toBe(TEXTS.description);
    expect(result.observations.slice(0, 6).map((o) => [o.key, o.title, o.description])).toEqual(
      OBSERVATION_KEYS.map((key) => [key, TEXTS.observations[key]?.title, TEXTS.observations[key]?.description]),
    );
    expect(result.observations[6]).toEqual(world.observations[6]);
    expect(result.actions.map((a) => [a.title, a.description])).toEqual(ACTION_KEYS.map((key) => [TEXTS.actions[key]?.title, TEXTS.actions[key]?.description]));
    expect(result.levels.map((l) => l.name)).toEqual([TEXTS.levels[1], TEXTS.levels[2]]);
    expect(result.strategies.map((s) => s.description)).toEqual([TEXTS.strategyDescriptions.EXPLORER, TEXTS.strategyDescriptions.CAUTIOUS, TEXTS.strategyDescriptions.REWARD_SEEKER]);
    expect(result.strategies.map((s) => s.title)).toEqual(['Explorer', 'Cautious', 'Reward seeker']);
    expect(world).toEqual(before);
    expect(result).not.toBe(world);

    const unknown = { ...world, worldKey: 'maze' };
    expect(localizeWorldView(unknown, UK)).toEqual(unknown);
  });

  // Red when `items` are skipped: the shop would keep the English item titles.
  it('X02 localizeWorldSummary replaces title, description and level names; localizeWorldTitle maps `Robotics` and keeps `Other`; localizeShopItems works by key and keeps an unknown item', () => {
    const summary = aWorldSummary({ worldKey: 'robotics', title: 'Robotics', description: 'en', levels: [{ stageNo: 1, name: 'Architect' }, { stageNo: 2, name: 'Trainer' }] });

    expect(localizeWorldSummary(summary, UK)).toEqual({ ...summary, title: TEXTS.title, description: TEXTS.description, levels: [{ stageNo: 1, name: TEXTS.levels[1] }, { stageNo: 2, name: TEXTS.levels[2] }] });
    expect(localizeWorldSummary({ ...summary, worldKey: 'maze' }, UK)).toEqual({ ...summary, worldKey: 'maze' });
    expect(localizeWorldTitle('Robotics', UK)).toBe('Робототехніка');
    expect(localizeWorldTitle('Other', UK)).toBe('Other');

    const catalogue = { stage: 1, walletBalance: 10, items: [aShopItem({ key: 'train.small', title: 'Short training', description: 'en' }), aShopItem({ key: 'unlisted', title: 'Keep', description: 'keep' })] };
    const result = localizeShopItems(catalogue, UK);

    expect(result.items.map((i) => [i.title, i.description])).toEqual([[TEXTS.items['train.small']?.title, TEXTS.items['train.small']?.description], ['Keep', 'keep']]);
    expect(result.items[0]?.price).toBe(catalogue.items[0]?.price);
  });

  // Red when `texts[world.worldKey]` is read without `Object.hasOwn` (a world named `constructor` gets Object's function), or `item.key in w.items` is used.
  it.each(['constructor', 'toString'])('J06 the inherited name `%s` is no world and no item: the server texts stay', (name) => {
    const world = { ...robotics(), worldKey: name };
    expect(localizeWorldView(world, UK)).toEqual(world);

    const summary = aWorldSummary({ worldKey: name, title: 'Server title', description: 'server description' });
    expect(localizeWorldSummary(summary, UK)).toEqual(summary);

    const catalogue = { stage: 1, walletBalance: 10, items: [aShopItem({ key: name, title: 'Server item', description: 'server text' })] };
    expect(localizeShopItems(catalogue, UK)).toEqual(catalogue);
  });
});

describe('worldTexts of five levels', () => {
  // Red when only stages 1 and 2 are translated: levels 3 to 5 keep the English server names.
  it("U07 localizeWorldView and localizeWorldSummary name levels 1 to 5 from uk WORLD_TEXTS.robotics.levels; a level 6 keeps the server's name", () => {
    const base = aLevelsWorld();
    const extra = base.levels[0];
    if (extra === undefined) throw new Error('no level');
    const world = { ...base, worldKey: 'robotics', levels: [...base.levels, { ...extra, stageNo: 6, name: 'Level 6' }] };
    const names = [...[1, 2, 3, 4, 5].map((n) => TEXTS.levels[n]), 'Level 6'];
    const summary = aWorldSummary({ worldKey: 'robotics', levels: world.levels.map(({ stageNo, name }) => ({ stageNo, name })) });

    expect(localizeWorldView(world, UK).levels.map((l) => l.name)).toEqual(names);
    expect(localizeWorldSummary(summary, UK).levels.map((l) => l.name)).toEqual(names);
  });
});
