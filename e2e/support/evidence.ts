import type { Browser, BrowserContext, Page, Request, Response, TestInfo, WebSocket } from '@playwright/test';

/*
 * Evidence for the job log: one stdout line per interesting event of every browser page a case opens,
 * so that a red case can be understood from the CI log without the screenshots. Switched on by
 * `E2E_EVIDENCE=true` (the CI sets it for the acceptance run; off locally unless set).
 *
 * Lines: application API mutations and every API answer with status 400 or more (with the problem
 * `code` and `detail`, the request's `commandId` and `expectedStateVersion`, the response's
 * `stateVersion` or `version`), failed requests, console errors and warnings, page errors, WebSocket
 * open, close and error. Every line starts with `[e2e <role> <short test title>]`.
 * Never printed: cookies, headers, tokens, recovery codes, passwords, join codes (the `by-code` path
 * segment), the fragment of a screen link, the query values of any URL. The fields a line builds itself
 * (method, path, status, problem `code`, `commandId`, versions) print as they are; only free text
 * (`detail`, console and page error text, failure text, an unparsable URL) goes through `mask`.
 */

/** True when `E2E_EVIDENCE` asks for evidence lines. */
export function evidenceEnabled(): boolean {
  return ['1', 'true'].includes((process.env.E2E_EVIDENCE ?? '').toLowerCase());
}

const SECRET_FIELD = /(token|code|password|cookie)(["'=:\s]+)[^"'&\s,}]+/gi;
const RECOVERY_CODE = /\b[A-HJ-NP-Z2-9]{4}-[A-HJ-NP-Z2-9]{4}\b/g;

/** Masks secret-looking fields (token, code, password, cookie) and recovery codes in free text. */
function mask(text: string): string {
  return text.replace(SECRET_FIELD, '$1$2***').replace(RECOVERY_CODE, '****-****');
}

/** Path and query of a URL with the query values and a join code of the path masked, and no fragment. */
function pathOf(url: string): string {
  try {
    const parsed = new URL(url);
    const query = parsed.search.replace(/([?&][^=&]+)=[^&]*/g, '$1=***');
    return `${parsed.pathname.replace(/(\/by-code\/)[^/]+/, '$1***')}${query}`;
  } catch {
    return mask(url);
  }
}

function socketUrl(url: string): string {
  try {
    const parsed = new URL(url);
    return `${parsed.origin}${parsed.pathname}${parsed.search.replace(/([?&][^=&]+)=[^&]*/g, '$1=***')}`;
  } catch {
    return mask(url);
  }
}

function asRecord(value: unknown): Record<string, unknown> | undefined {
  return typeof value === 'object' && value !== null && !Array.isArray(value) ? (value as Record<string, unknown>) : undefined;
}

/** Role of a page by the tree it shows: the pages are told apart by the path of their current URL. */
function roleOf(page: Page, index: number): string {
  const path = (() => {
    try {
      return new URL(page.url()).pathname;
    } catch {
      return '';
    }
  })();
  if (path.startsWith('/admin')) return `teacher#${String(index)}`;
  if (path.startsWith('/screen')) return `screen#${String(index)}`;
  if (path.startsWith('/player')) return `pupil#${String(index)}`;
  return `page#${String(index)}`;
}

/** What the hooks of one case collect. */
export interface EvidenceSink {
  /** Print the evidence lines (`E2E_EVIDENCE`). */
  print: boolean;
  /** `METHOD path` of every 403 `CSRF_INVALID` a page of the case received. */
  csrfRefusals: string[];
  /** Reads in flight; await them before looking at `csrfRefusals`. */
  pending: Promise<void>[];
}

function observePage(page: Page, index: number, title: string, sink: EvidenceSink): void {
  const say = (text: string): void => {
    if (sink.print) console.log(`[e2e ${roleOf(page, index)} ${title}] ${text}`);
  };

  // The guard of every case, independent of the printing switch: a page that got a CSRF refusal
  // repeated the request once (the client does), which hides the refusal from the case.
  page.on('response', (response: Response) => {
    if (response.status() !== 403 || !response.url().includes('/api/')) return;
    sink.pending.push(
      (async () => {
        try {
          const body = asRecord(await response.json());
          if (body?.code === 'CSRF_INVALID') sink.csrfRefusals.push(`${response.request().method()} ${pathOf(response.url())}`);
        } catch {
          // body gone (the page navigated or closed)
        }
      })(),
    );
  });

  page.on('response', (response: Response) => {
    if (!sink.print) return;
    void (async () => {
      const request = response.request();
      const path = pathOf(request.url());
      if (!path.includes('/api/')) return;
      const status = response.status();
      const method = request.method();
      const mutation = method !== 'GET' && method !== 'HEAD' && method !== 'OPTIONS';
      if (!mutation && status < 400) return;
      const parts = [`${method} ${path} -> ${String(status)}`];
      if (mutation) {
        try {
          const sent = asRecord(request.postDataJSON());
          if (sent?.commandId !== undefined) parts.push(`commandId=${JSON.stringify(sent.commandId)}`);
          if (sent?.expectedStateVersion !== undefined) parts.push(`expectedStateVersion=${JSON.stringify(sent.expectedStateVersion)}`);
        } catch {
          // no JSON body
        }
      }
      try {
        const body = asRecord(await response.json());
        if (body !== undefined) {
          if (status >= 400) {
            if (body.code !== undefined) parts.push(`code=${JSON.stringify(body.code)}`);
            if (typeof body.detail === 'string') parts.push(`detail=${mask(body.detail.slice(0, 200))}`);
            if (body.currentStateVersion !== undefined) parts.push(`currentStateVersion=${JSON.stringify(body.currentStateVersion)}`);
          } else {
            if (body.stateVersion !== undefined) parts.push(`stateVersion=${JSON.stringify(body.stateVersion)}`);
            if (body.version !== undefined) parts.push(`version=${JSON.stringify(body.version)}`);
          }
        }
      } catch {
        parts.push('(body not readable)');
      }
      say(parts.join(' '));
    })();
  });

  page.on('requestfailed', (request: Request) => {
    const path = pathOf(request.url());
    say(`requestfailed ${request.method()} ${path} ${mask(request.failure()?.errorText ?? '')}`);
  });
  page.on('console', (message) => {
    if (message.type() === 'error' || message.type() === 'warning') say(`console.${message.type()} ${mask(message.text().slice(0, 400))}`);
  });
  page.on('pageerror', (error) => {
    say(`pageerror ${mask(error.message.slice(0, 400))}`);
  });
  page.on('websocket', (socket: WebSocket) => {
    say(`websocket open ${socketUrl(socket.url())}`);
    socket.on('close', () => {
      say(`websocket close ${socketUrl(socket.url())}`);
    });
    socket.on('socketerror', (error) => {
      say(`websocket socketerror ${socketUrl(socket.url())} ${mask(error)}`);
    });
  });
}

function observeContext(context: BrowserContext, contextIndex: number, title: string, sink: EvidenceSink): void {
  let pages = 0;
  const attach = (page: Page): void => {
    pages += 1;
    observePage(page, contextIndex * 10 + pages, title, sink);
  };
  context.pages().forEach(attach);
  context.on('page', attach);
}

/**
 * Hooks every context the case opens with `browser.newContext` (the role fixtures and the cases that
 * open their own). Pages are watched for 403 `CSRF_INVALID` always, and print evidence lines when
 * `print` is set. Requests made through the REST helpers (`fixtures/`) do not pass a page and are not
 * watched: the cases that send a missing or wrong CSRF header on purpose do it that way.
 *
 * @returns the sink and the function that undoes the hook
 */
export function installEvidence(browser: Browser, testInfo: TestInfo, print: boolean): { sink: EvidenceSink; undo: () => void } {
  const title = testInfo.title.slice(0, 40);
  const sink: EvidenceSink = { print, csrfRefusals: [], pending: [] };
  const original = browser.newContext.bind(browser);
  let count = 0;
  browser.newContext = async (...args: Parameters<Browser['newContext']>): Promise<BrowserContext> => {
    const context = await original(...args);
    count += 1;
    observeContext(context, count, title, sink);
    return context;
  };
  return {
    sink,
    undo: () => {
      browser.newContext = original;
    },
  };
}
