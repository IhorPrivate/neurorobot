import { WORLD_TEXTS } from '@/constants/worldTexts';
import type { WorldViewDto, WorldSummaryDto, ShopCatalogueResponse } from '@/types';
import type { WorldTexts } from '@/constants/texts/shape';

/** Overrides of the server's world texts, keyed by world key. */
type Texts = Readonly<Record<string, WorldTexts>>;

/** The level name of a stage in a world's overrides, or the server's name when there is none. */
function levelName(texts: WorldTexts, stageNo: number, serverName: string): string {
  return stageNo === 1 || stageNo === 2 ? texts.levels[stageNo] : serverName;
}

/**
 * Replaces the server's English texts of a world with the interface-language ones; a missing world or key keeps the server text.
 *
 * @param world - the world as the server sent it
 * @param texts - overrides by world key, default the dictionary of the interface language
 * @returns a new object: title, description, observations, actions, level names and strategy descriptions
 */
export function localizeWorldView(world: WorldViewDto, texts: Texts = WORLD_TEXTS): WorldViewDto {
  const t = Object.hasOwn(texts, world.worldKey) ? texts[world.worldKey] : undefined;
  if (t === undefined) return world;
  return {
    ...world,
    title: t.title,
    description: t.description,
    observations: world.observations.map((o) => ({ ...o, ...t.observations[o.key] })),
    actions: world.actions.map((a) => ({ ...a, ...t.actions[a.key] })),
    levels: world.levels.map((l) => ({ ...l, name: levelName(t, l.stageNo, l.name) })),
    strategies: world.strategies.map((s) => ({ ...s, description: t.strategyDescriptions[s.strategy] })),
  };
}

/**
 * Replaces the server's English texts of a world summary with the interface-language ones.
 *
 * @param world - the summary as the server sent it
 * @param texts - overrides by world key, default the dictionary of the interface language
 * @returns a new object: title, description and level names
 */
export function localizeWorldSummary(world: WorldSummaryDto, texts: Texts = WORLD_TEXTS): WorldSummaryDto {
  const t = Object.hasOwn(texts, world.worldKey) ? texts[world.worldKey] : undefined;
  if (t === undefined) return world;
  return {
    ...world,
    title: t.title,
    description: t.description,
    levels: world.levels.map((l) => ({ ...l, name: levelName(t, l.stageNo, l.name) })),
  };
}

/**
 * Translates a world title that arrives without its world key.
 *
 * @param title - the title as the server sent it
 * @param texts - overrides by world key, default the dictionary of the interface language
 * @returns the title of the world whose `serverTitle` equals `title`, else `title`
 */
export function localizeWorldTitle(title: string, texts: Texts = WORLD_TEXTS): string {
  return Object.values(texts).find((t) => t.serverTitle === title)?.title ?? title;
}

/**
 * Replaces the title and description of shop items; items are found by key over all worlds.
 *
 * @param catalogue - the catalogue as the server sent it
 * @param texts - overrides by world key, default the dictionary of the interface language
 * @returns a new object
 */
export function localizeShopItems(catalogue: ShopCatalogueResponse, texts: Texts = WORLD_TEXTS): ShopCatalogueResponse {
  const worlds = Object.values(texts);
  return {
    ...catalogue,
    items: catalogue.items.map((item) => {
      const found = worlds.find((w) => Object.hasOwn(w.items, item.key))?.items[item.key];
      return found === undefined ? item : { ...item, title: found.title, description: found.description };
    }),
  };
}
