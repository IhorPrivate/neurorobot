import { ADMIN_TEXTS } from '@/constants/adminTexts';

/** The members of an `ApiProblem` this module reads; a network error has none of them. */
interface ProblemLike {
  status: number;
  code: string;
  problem?: { retryAfterSeconds?: number };
}

/** Narrows a caught value to the problem members without importing the service layer. */
function asProblemLike(error: unknown): ProblemLike | null {
  if (typeof error !== 'object' || error === null) return null;
  const { status, code } = error as Record<string, unknown>;
  if (typeof status !== 'number' || typeof code !== 'string') return null;
  return error as ProblemLike;
}

/** Fallback delay of a rate-limited answer that names none. */
const DEFAULT_RETRY_SECONDS = 60;

/**
 * Russian text of a failed call. Decides on the problem code, never on the server text; a network
 * error (no answer, status 0) and anything unknown gets the matching generic text.
 *
 * @param error - a caught value
 */
export function problemText(error: unknown): string {
  const problem = asProblemLike(error);
  if (problem === null || problem.status === 0) return ADMIN_TEXTS.PROBLEM.NETWORK;
  switch (problem.code) {
    case 'INVALID_CREDENTIALS':
      return ADMIN_TEXTS.PROBLEM.INVALID_CREDENTIALS;
    case 'RATE_LIMITED':
      return ADMIN_TEXTS.PROBLEM.RATE_LIMITED(problem.problem?.retryAfterSeconds ?? DEFAULT_RETRY_SECONDS);
    case 'CSRF_INVALID':
      return ADMIN_TEXTS.PROBLEM.CSRF;
    case 'STATE_VERSION_CONFLICT':
    case 'ILLEGAL_TRANSITION':
      return ADMIN_TEXTS.PROBLEM.CONFLICT;
    case 'ACTIVE_SESSION_EXISTS':
      return ADMIN_TEXTS.PROBLEM.ACTIVE_SESSION_EXISTS;
    case 'UNAUTHENTICATED':
      return ADMIN_TEXTS.PROBLEM.UNAUTHENTICATED;
    default:
      return ADMIN_TEXTS.PROBLEM.OTHER;
  }
}

/**
 * True for an answer that says the teacher is not logged in (HTTP 401).
 *
 * @param error - a caught value
 */
export function isUnauthorised(error: unknown): boolean {
  return asProblemLike(error)?.status === 401;
}
