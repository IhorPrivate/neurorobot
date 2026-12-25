/*
 * The robotics world's manifest as the contract states it: the first `json` block of `docs/contracts/robotics-world-v1.md`.
 * The one reader of that file for the tests of the texts.
 */
import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

/** The parts of the manifest that tests read. */
export interface WorldManifest {
  title: string;
  observations: Array<{ key: string }>;
  actions: Array<{ key: string }>;
  levels: Array<{ stageNo: number; name: string }>;
  strategies: Array<{ strategy: string }>;
  upgrades: Array<{ key: string; title: string }>;
}

/** Reads the manifest from the contract file; throws when the file has no `json` block. */
export function worldManifest(): WorldManifest {
  const markdown = readFileSync(resolve(import.meta.dirname, '../../../docs/contracts/robotics-world-v1.md'), 'utf8');
  const json = /```json\n([\s\S]*?)```/.exec(markdown)?.[1];
  if (json === undefined) throw new Error('no JSON block in robotics-world-v1.md');
  return JSON.parse(json) as WorldManifest;
}

/** The levels of the world: number and English name. */
export const LEVELS: ReadonlyArray<{ number: number; name: string }> = worldManifest().levels.map((level) => ({ number: level.stageNo, name: level.name }));

/** The shop items of the world: key and English name. */
export const ITEMS: ReadonlyArray<{ key: string; name: string }> = worldManifest().upgrades.map((item) => ({ key: item.key, name: item.title }));
