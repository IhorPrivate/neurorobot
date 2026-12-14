import { COMMAND_TEXTS, PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import type { AvatarDto, ProblemCode, ProblemDetail } from '@/types';

/** Session code of the contract: six characters without 0, 1, I, O. */
export const SESSION_CODE_PATTERN = /^[A-HJ-NP-Z2-9]{6}$/;
/** Recovery code of the contract: two groups of four. */
export const RECOVERY_CODE_PATTERN = /^[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}$/;
/** Alias and robot name of the contract (2 to 20 characters). */
export const NAME_PATTERN = /^[\p{L}\p{N}][\p{L}\p{N} _-]{1,19}$/u;

/** Every choice the contract knows, used until the session's own options are loaded. */
export const AVATAR_CHOICES: {
  bodyColor: ReadonlyArray<AvatarDto['bodyColor']>;
  eyeStyle: ReadonlyArray<AvatarDto['eyeStyle']>;
  detail: ReadonlyArray<AvatarDto['detail']>;
} = {
  bodyColor: ['SKY', 'TEAL', 'MINT', 'VIOLET', 'AMBER', 'CORAL'],
  eyeStyle: ['ROUND', 'OVAL', 'VISOR', 'PIXEL'],
  detail: ['NONE', 'ANTENNA', 'STRIPES', 'BOLTS'],
};

/**
 * A typed session code: no spaces, upper case, at most six characters.
 *
 * @param raw - what the pupil typed
 */
export function normaliseSessionCode(raw: string): string {
  return raw.replace(/\s+/g, '').toUpperCase().slice(0, 6);
}

/**
 * A typed recovery code: no spaces, upper case, a hyphen after the fourth character.
 *
 * @param raw - what the pupil typed
 */
export function normaliseRecoveryCode(raw: string): string {
  const compact = raw.replace(/[\s-]+/g, '').toUpperCase().slice(0, 8);
  return compact.length > 4 ? `${compact.slice(0, 4)}-${compact.slice(4)}` : compact;
}

/** True for a complete session code. */
export function isSessionCode(code: string): boolean {
  return SESSION_CODE_PATTERN.test(code);
}

/** True for a complete recovery code. */
export function isRecoveryCode(code: string): boolean {
  return RECOVERY_CODE_PATTERN.test(code);
}

/**
 * Checks an alias.
 *
 * @param raw - what the pupil typed (trimmed here)
 * @returns the text to show, or null when valid
 */
export function validateAlias(raw: string): string | null {
  return NAME_PATTERN.test(raw.trim()) ? null : SHELL_TEXTS.JOIN.ALIAS_INVALID;
}

/**
 * Checks a robot name.
 *
 * @param raw - what the pupil typed (trimmed here)
 * @returns the text to show, or null when valid
 */
export function validateRobotName(raw: string): string | null {
  return NAME_PATTERN.test(raw.trim()) ? null : SHELL_TEXTS.JOIN.ROBOT_NAME_INVALID;
}

/** Texts of a refused join, by the field they belong to. */
export interface JoinErrorTexts {
  code: string | null;
  alias: string | null;
  robotName: string | null;
  general: string | null;
}

/**
 * Sorts the answer of a refused join or recovery into the fields it belongs to.
 *
 * @param error - code and body of the problem, or null for a network error
 */
export function joinErrorTexts(error: { code: ProblemCode; problem: ProblemDetail } | null): JoinErrorTexts {
  const none: JoinErrorTexts = { code: null, alias: null, robotName: null, general: null };
  if (error === null) return { ...none, general: COMMAND_TEXTS.NETWORK };
  const { code } = error;
  if (code === 'ALIAS_TAKEN' || code === 'ALIAS_REJECTED') return { ...none, alias: PROBLEM_TEXTS[code] };
  if (code === 'SESSION_NOT_FOUND' || code === 'SESSION_NOT_JOINABLE' || code === 'SESSION_FULL') {
    return { ...none, code: PROBLEM_TEXTS[code] };
  }
  if (code === 'RATE_LIMITED') {
    return { ...none, general: COMMAND_TEXTS.RATE_LIMITED(error.problem.retryAfterSeconds ?? 1) };
  }
  if (code === 'VALIDATION_FAILED') {
      const fields = error.problem.errors ?? [];
      const has = (name: string): boolean => fields.some((field) => field.field === name);
    return {
        code: has('sessionCode') ? SHELL_TEXTS.JOIN.CODE_INVALID : null,
        alias: has('alias') ? SHELL_TEXTS.JOIN.ALIAS_INVALID : null,
        robotName: has('robotName') ? SHELL_TEXTS.JOIN.ROBOT_NAME_INVALID : null,
        general: fields.length === 0 ? PROBLEM_TEXTS.VALIDATION_FAILED : null,
    };
  }
  return { ...none, general: PROBLEM_TEXTS[code] };
}
