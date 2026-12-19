import { describe, expect, it, vi } from 'vitest';

import { aWorldSummary } from '@/test/adminBuilders';
import { aPlayerWorld, aShopItem } from '@/test/playerBuilders';

import { localizeShopItems, localizeWorldSummary, localizeWorldTitle, localizeWorldView } from './worldTexts';

vi.mock(import('@/utils/language'), async (orig) => ({ ...(await orig()), LANGUAGE: 'en' as const, DECIMAL_SEPARATOR: '.' }));

describe('worldTexts in English', () => {
  // Red when `WORLD_TEXTS` is the Ukrainian dictionary in English too (`WORLD_TEXTS = uk.WORLD_TEXTS` always): the server's English texts would be replaced.
  it('X03 every localize function returns texts equal to the input', () => {
    const world = { ...aPlayerWorld(), worldKey: 'robotics', title: 'Robotics' };
    const summary = aWorldSummary({ worldKey: 'robotics', title: 'Robotics' });
    const catalogue = { stage: 1, walletBalance: 10, items: [aShopItem({ key: 'train.small', title: 'Short training' })] };

    expect(localizeWorldView(world)).toEqual(world);
    expect(localizeWorldSummary(summary)).toEqual(summary);
    expect(localizeWorldTitle('Robotics')).toBe('Robotics');
    expect(localizeShopItems(catalogue)).toEqual(catalogue);
  });
});
