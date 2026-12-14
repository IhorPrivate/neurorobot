import { describe, expect, it } from 'vitest';

import { COMMAND_TEXTS, PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';

import { aProblem } from '@/test/playerBuilders';

import { joinErrorTexts, validateAlias, validateRobotName } from './joinValidation';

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

  // Red when `SESSION_FULL` goes to the general text instead of the code field.
  it('T83 joinErrorTexts: network gives the network text; RATE_LIMITED names the seconds (1 when absent); VALIDATION_FAILED marks the fields of errors, or the general text without any; SESSION_FULL sits at the code; other codes give the general text', () => {
    const none = { code: null, alias: null, robotName: null, general: null };
    expect(joinErrorTexts(null)).toEqual({ ...none, general: COMMAND_TEXTS.NETWORK });
    expect(joinErrorTexts(aProblem(429, 'RATE_LIMITED', { retryAfterSeconds: 7 }))).toEqual({ ...none, general: COMMAND_TEXTS.RATE_LIMITED(7) });
    expect(joinErrorTexts(aProblem(429, 'RATE_LIMITED'))).toEqual({ ...none, general: COMMAND_TEXTS.RATE_LIMITED(1) });
    const fields = [{ field: 'alias', message: 'x' }, { field: 'robotName', message: 'y' }];
    expect(joinErrorTexts(aProblem(400, 'VALIDATION_FAILED', { errors: fields }))).toEqual({
      code: null,
      alias: SHELL_TEXTS.JOIN.ALIAS_INVALID,
      robotName: SHELL_TEXTS.JOIN.ROBOT_NAME_INVALID,
      general: null,
    });
    expect(joinErrorTexts(aProblem(400, 'VALIDATION_FAILED', { errors: [{ field: 'sessionCode', message: 'z' }] })).code).toBe(SHELL_TEXTS.JOIN.CODE_INVALID);
    expect(joinErrorTexts(aProblem(400, 'VALIDATION_FAILED')).general).toBe(PROBLEM_TEXTS.VALIDATION_FAILED);
    expect(joinErrorTexts(aProblem(409, 'SESSION_FULL'))).toEqual({ ...none, code: PROBLEM_TEXTS.SESSION_FULL });
    expect(joinErrorTexts(aProblem(500, 'INTERNAL_ERROR'))).toEqual({ ...none, general: PROBLEM_TEXTS.INTERNAL_ERROR });
  });
});
