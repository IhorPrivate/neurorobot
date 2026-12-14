import { describe, expect, it } from 'vitest';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { aProblem } from '@/test/adminBuilders';

import { isUnauthorised, problemText } from './adminProblems';

const P = ADMIN_TEXTS.PROBLEM;

describe('problemText', () => {
  // Red when a network error (no status) is mapped to the unknown text.
  it('T15 maps codes to their texts; a rate limit names the seconds; no answer is the network text; unknown is OTHER', () => {
    expect(problemText(aProblem('INVALID_CREDENTIALS', 401))).toBe(P.INVALID_CREDENTIALS);
    expect(problemText(aProblem('RATE_LIMITED', 429, { retryAfterSeconds: 12 }))).toBe(P.RATE_LIMITED(12));
    expect(problemText(aProblem('RATE_LIMITED', 429))).toBe(P.RATE_LIMITED(60));
    expect(problemText(aProblem('STATE_VERSION_CONFLICT', 409))).toBe(P.CONFLICT);
    expect(problemText(aProblem('ILLEGAL_TRANSITION', 409))).toBe(P.CONFLICT);
    expect(problemText(aProblem('ACTIVE_SESSION_EXISTS', 409))).toBe(P.ACTIVE_SESSION_EXISTS);
    expect(problemText(aProblem('CSRF_INVALID', 403))).toBe(P.CSRF);
    expect(problemText(aProblem('UNAUTHENTICATED', 401))).toBe(P.UNAUTHENTICATED);
    expect(problemText(aProblem('INTERNAL_ERROR', 0))).toBe(P.NETWORK);
    expect(problemText(new Error('Network Error'))).toBe(P.NETWORK);
    expect(problemText('boom')).toBe(P.NETWORK);
    expect(problemText(aProblem('SESSION_FINISHED', 409, { detail: 'Занятие уже завершено' }))).toBe(P.OTHER);
  });

  it('T15b isUnauthorised holds only for status 401', () => {
    expect(isUnauthorised(aProblem('UNAUTHENTICATED', 401))).toBe(true);
    expect(isUnauthorised(aProblem('FORBIDDEN', 403))).toBe(false);
    expect(isUnauthorised(new Error('x'))).toBe(false);
    expect(isUnauthorised(null)).toBe(false);
  });
});
