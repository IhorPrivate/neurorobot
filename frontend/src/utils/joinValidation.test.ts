import { describe, expect, it } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';

import { validateAlias, validateRobotName } from './joinValidation';

describe('joinValidation', () => {
  // Red when the `u` flag is dropped from the pattern: `\p{L}` then matches nothing and Cyrillic is rejected.
  it('T16 validateAlias and validateRobotName trim, accept 2-20 letters (Cyrillic too) and digits, reject a leading _, - or space and other symbols', () => {
    const ok = ['Мышонок', 'ab', '  Робик 7  ', 'R2_D2', 'Вася-Вася', 'a'.repeat(20), 'Ёжик 1'];
    const bad = ['a', '', '   ', 'a'.repeat(21), '_ab', '-ab', 'a<b', 'ab!', 'a😀b'];

    for (const name of ok) {
      expect(validateAlias(name), name).toBeNull();
      expect(validateRobotName(name), name).toBeNull();
    }
    for (const name of bad) {
      expect(validateAlias(name), name).toBe(SHELL_TEXTS.JOIN.ALIAS_INVALID);
      expect(validateRobotName(name), name).toBe(SHELL_TEXTS.JOIN.ROBOT_NAME_INVALID);
    }
  });
});
