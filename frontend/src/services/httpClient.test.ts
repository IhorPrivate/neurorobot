import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

import { type FakeHandler, type FakeHttp, fakeHttp, networkError } from '@/test/fakes/fakeHttp';
import type { ProblemDetail } from '@/types';

// eslint-disable-next-line @typescript-eslint/consistent-type-imports -- the type of a module loaded afresh per test
type HttpClientModule = typeof import('./httpClient');

const conflict: ProblemDetail = {
  type: 'urn:neurorobot:problem:state-version-conflict',
  title: 'State version conflict',
  status: 409,
  detail: 'The state changed; reload it.',
  instance: '/api/v1/player/ready',
  code: 'STATE_VERSION_CONFLICT',
  currentStateVersion: 8,
};

let client: HttpClientModule;
let fake: FakeHttp;

/** A fresh module per test: `ensureCsrf` remembers its request for the life of the module. */
async function load(handler: FakeHandler): Promise<void> {
  vi.resetModules();
  client = await import('./httpClient');
  fake = fakeHttp(client.http, handler);
}

/** The rejection of a request that must fail. */
async function rejection(request: Promise<unknown>): Promise<unknown> {
  return request.then(
    () => {
      throw new Error('the request did not reject');
    },
    (error: unknown) => error,
  );
}

beforeEach(async () => {
  await load(() => ({ status: 200, data: {} }));
});

afterEach(() => {
  fake.restore();
});

describe('http', () => {
  it('is configured for the same-origin API with cookies and the CSRF names of the contract', () => {
    expect(client.http.defaults.baseURL).toBe('/api/v1');
    expect(client.http.defaults.withCredentials).toBe(true);
    expect(client.http.defaults.xsrfCookieName).toBe('XSRF-TOKEN');
    expect(client.http.defaults.xsrfHeaderName).toBe('X-XSRF-TOKEN');
  });

  it('resolves a 2xx answer with the axios response', async () => {
    await load(() => ({ status: 200, data: { version: 3 } }));

    const response = await client.http.get<{ version: number }>('/player/me/snapshot');

    expect(response.data).toEqual({ version: 3 });
    expect(fake.requests[0]?.url).toBe('/player/me/snapshot');
  });
});

describe('error mapping', () => {
  it('rejects a problem-details answer with an ApiProblem that carries status, code and body', async () => {
    await load(() => ({ status: 409, data: conflict }));

    const error = await rejection(client.http.post('/player/ready', {}));

    expect(error).toBeInstanceOf(client.ApiProblem);
    expect(error).toMatchObject({
      name: 'ApiProblem',
      status: 409,
      code: 'STATE_VERSION_CONFLICT',
      message: 'The state changed; reload it.',
      problem: conflict,
    });
  });

  it('uses the title as the message when the problem has no detail', async () => {
    const { detail: _detail, ...withoutDetail } = conflict;
    await load(() => ({ status: 409, data: withoutDetail }));

    const error = await rejection(client.http.post('/player/ready', {}));

    expect(error).toMatchObject({ message: 'State version conflict' });
  });

  it('rejects a non-2xx answer without a problem body as INTERNAL_ERROR with the real status', async () => {
    await load(() => ({ status: 502, statusText: 'Bad Gateway', data: '<html>502</html>' }));

    const error = await rejection(client.http.get('/player/me/snapshot'));

    expect(error).toBeInstanceOf(client.ApiProblem);
    expect(error).toMatchObject({
      status: 502,
      code: 'INTERNAL_ERROR',
      problem: { type: 'about:blank', title: 'Bad Gateway', status: 502, code: 'INTERNAL_ERROR' },
    });
  });

  it('names the status in the title when the answer has no status text', async () => {
    await load(() => ({ status: 503, data: null }));

    const error = await rejection(client.http.get('/player/me/snapshot'));

    expect(error).toMatchObject({ status: 503, problem: { title: 'HTTP 503' } });
  });

  it('does not take an object without the problem members for problem details', async () => {
    await load(() => ({ status: 400, statusText: 'Bad Request', data: { code: 'VALIDATION_FAILED' } }));

    const error = await rejection(client.http.post('/join', {}));

    expect(error).toMatchObject({ status: 400, code: 'INTERNAL_ERROR' });
  });

  it('passes a network error on unchanged, so that it is not an ApiProblem', async () => {
    await load((config) => {
      throw networkError(config);
    });

    const error = await rejection(client.http.get('/player/me/snapshot'));

    expect(client.isApiProblem(error)).toBe(false);
    expect(error).toMatchObject({ code: 'ERR_NETWORK', message: 'Network Error' });
  });

  it('passes an error that did not come from axios on unchanged', async () => {
    const failure = new TypeError('adapter broke');
    await load(() => {
      throw failure;
    });

    const error = await rejection(client.http.get('/player/me/snapshot'));

    expect(error).toBe(failure);
  });

  it('wraps a rejection that is not an Error', async () => {
    await load(() => {
      // eslint-disable-next-line @typescript-eslint/only-throw-error -- the case under test
      throw 'boom';
    });

    const error = await rejection(client.http.get('/player/me/snapshot'));

    expect(error).toBeInstanceOf(Error);
    expect(error).toMatchObject({ message: 'Request failed', cause: 'boom' });
  });
});

describe('isApiProblem', () => {
  it('holds for an ApiProblem, and for a given code only when the code matches', () => {
    const problem = new client.ApiProblem(conflict);

    expect(client.isApiProblem(problem)).toBe(true);
    expect(client.isApiProblem(problem, 'STATE_VERSION_CONFLICT')).toBe(true);
    expect(client.isApiProblem(problem, 'SESSION_PAUSED')).toBe(false);
  });

  it('does not hold for other values', () => {
    expect(client.isApiProblem(new Error('x'))).toBe(false);
    expect(client.isApiProblem(conflict)).toBe(false);
    expect(client.isApiProblem(null)).toBe(false);
  });
});

describe('ensureCsrf', () => {
  it('calls GET /csrf once for concurrent and for later callers', async () => {
    await Promise.all([client.ensureCsrf(), client.ensureCsrf()]);
    await client.ensureCsrf();

    expect(fake.requests.map((request) => `${String(request.method)} ${String(request.url)}`)).toEqual(['get /csrf']);
  });

  it('forgets a failed request, so that the next call tries again', async () => {
    let attempt = 0;
    await load(() => {
      attempt += 1;
      return attempt === 1
        ? { status: 429, data: { type: 'urn:neurorobot:problem:rate-limited', title: 'Too many requests', status: 429, code: 'RATE_LIMITED', retryAfterSeconds: 2 } }
        : { status: 200, data: {} };
    });

    const first = await rejection(client.ensureCsrf());
    await client.ensureCsrf();

    expect(client.isApiProblem(first, 'RATE_LIMITED')).toBe(true);
    expect(fake.requests).toHaveLength(2);
  });
});

const csrfInvalid: ProblemDetail = {
  type: 'urn:neurorobot:problem:csrf-invalid',
  title: 'Forbidden',
  status: 403,
  detail: 'The CSRF token is missing or wrong',
  code: 'CSRF_INVALID',
};

/** Answers like `handler`, but fails with a network error after ten requests: a retry loop then ends in a red test, not a hang. */
function guarded(handler: FakeHandler): FakeHandler {
  let received = 0;
  return (config) => {
    received += 1;
    if (received > 10) throw networkError(config);
    return handler(config);
  };
}

/** `method url` of every request the fake backend received. */
function sent(): string[] {
  return fake.requests.map((request) => `${String(request.method)} ${String(request.url)}`);
}

describe('recovery from CSRF_INVALID', () => {
  // Red when the bootstrap is not forgotten (no second GET /csrf), or the request is not repeated (the call rejects).
  it('CT-6 a POST refused with CSRF_INVALID is repeated once after a new GET /csrf, with the same url, method and body', async () => {
    let posts = 0;
    await load((config) => {
      if (config.url === '/csrf') return { status: 200, data: {} };
      posts += 1;
      return posts === 1 ? { status: 403, data: csrfInvalid } : { status: 200, data: { stateVersion: 9 } };
    });
    await client.ensureCsrf();

    const response = await client.http.post<{ stateVersion: number }>('/player/ready', { commandId: client.newCommandId() });

    expect(response.data).toEqual({ stateVersion: 9 });
    expect(sent()).toEqual(['get /csrf', 'post /player/ready', 'get /csrf', 'post /player/ready']);
    const [first, second] = fake.requests.filter((request) => request.method === 'post');
    expect(second?.url).toBe(first?.url);
    expect(second?.data).toBe(first?.data);
    expect(String(second?.data)).toContain('commandId');
  });

  // Red when the repeated request may be repeated again (the `csrfRetried` check is dropped): the calls never end.
  it('CT-7 a POST refused with CSRF_INVALID every time rejects with that problem after exactly three requests', async () => {
    await load(guarded((config) => (config.url === '/csrf' ? { status: 200, data: {} } : { status: 403, data: csrfInvalid })));

    const error = await rejection(client.http.post('/player/ready', {}));

    expect(client.isApiProblem(error, 'CSRF_INVALID')).toBe(true);
    expect(sent()).toEqual(['post /player/ready', 'get /csrf', 'post /player/ready']);
  });

  // Red when every 403 is repeated whatever its code, or a failed GET /csrf is swallowed and the POST goes out again.
  it.each([
    ['403 FORBIDDEN', { status: 403, data: { type: 'urn:neurorobot:problem:forbidden', title: 'Forbidden', status: 403, code: 'FORBIDDEN' } }],
    ['409 conflict', { status: 409, data: conflict }],
  ])('CT-8 %s is not repeated: one request', async (_name, reply) => {
    await load(guarded(() => reply));

    const error = await rejection(client.http.post('/player/ready', {}));

    expect(client.isApiProblem(error)).toBe(true);
    expect(sent()).toEqual(['post /player/ready']);
  });

  it('CT-8 a network error is not repeated: one request', async () => {
    await load((config) => {
      throw networkError(config);
    });

    const error = await rejection(client.http.post('/player/ready', {}));

    expect(client.isApiProblem(error)).toBe(false);
    expect(sent()).toEqual(['post /player/ready']);
  });

  it('CT-8 a GET /csrf that fails during the recovery rejects with its problem and the POST is not sent again', async () => {
    const limited: ProblemDetail = {
      type: 'urn:neurorobot:problem:rate-limited',
      title: 'Too many requests',
      status: 429,
      code: 'RATE_LIMITED',
      retryAfterSeconds: 2,
    };
    await load((config) => (config.url === '/csrf' ? { status: 429, data: limited } : { status: 403, data: csrfInvalid }));

    const error = await rejection(client.http.post('/player/ready', {}));

    expect(client.isApiProblem(error, 'RATE_LIMITED')).toBe(true);
    expect(sent()).toEqual(['post /player/ready', 'get /csrf']);
  });
});

describe('newCommandId', () => {
  it('returns a new UUID on every call', () => {
    const first = client.newCommandId();
    const second = client.newCommandId();

    expect(first).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
    expect(second).not.toBe(first);
  });

  it('returns a new UUID over plain HTTP, where the browser has no crypto.randomUUID', () => {
    const getRandomValues = crypto.getRandomValues.bind(crypto);
    vi.stubGlobal('crypto', { getRandomValues });
    try {
      const first = client.newCommandId();
      const second = client.newCommandId();

      expect(first).toMatch(/^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/);
      expect(second).not.toBe(first);
    } finally {
      vi.unstubAllGlobals();
    }
  });
});
