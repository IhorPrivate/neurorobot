import type { Page, Request, Response } from '@playwright/test';

/**
 * The server applies the first matching request, the client sees a network error: `route.fetch()`
 * sends it on, then `route.abort('failed')` drops the answer. Later matching requests pass through.
 *
 * @param url - glob or pattern of the request URL, for example `**\/api/v1/player/upgrades`
 * @param method - HTTP method to match (default POST)
 * @returns `lost()` is true once an answer was dropped
 */
export async function loseNextAnswer(page: Page, url: string | RegExp, method = 'POST'): Promise<{ lost: () => boolean }> {
  const state = { lost: false };
  await page.route(url, async (route) => {
    if (state.lost || route.request().method() !== method) {
      await route.continue();
      return;
    }
    state.lost = true;
    await route.fetch();
    await route.abort('failed');
  });
  return { lost: () => state.lost };
}

/**
 * Aborts the next matching request before it leaves the browser: the server never sees it (the sibling of `loseNextAnswer`,
 * which lets the request through and drops only the answer).
 *
 * @param page - the page whose request is lost
 * @param url - URL pattern of the route
 * @param method - HTTP method to match (default POST)
 * @returns `lost()` is true once a request was dropped
 */
export async function loseNextRequest(page: Page, url: string | RegExp, method = 'POST'): Promise<{ lost: () => boolean }> {
  const state = { lost: false };
  await page.route(url, async (route) => {
    if (state.lost || route.request().method() !== method) {
      await route.continue();
      return;
    }
    state.lost = true;
    await route.abort('failed');
  });
  return { lost: () => state.lost };
}

/** Collects every response of the page that satisfies the predicate (for example 429 on the teacher page). */
export function watchResponses(page: Page, predicate: (response: Response) => boolean): { list: () => Response[] } {
  const seen: Response[] = [];
  page.on('response', (response) => {
    if (predicate(response)) seen.push(response);
  });
  return { list: () => [...seen] };
}

/**
 * Counts the requests of the page that satisfy the predicate, by the time they left the browser.
 *
 * @returns `busiestMinute()` is the most requests in any 60 s window so far
 */
export function watchRequestRate(page: Page, predicate: (request: Request) => boolean): { busiestMinute: () => number } {
  const times: number[] = [];
  page.on('request', (request) => {
    if (predicate(request)) times.push(Date.now());
  });
  return {
    busiestMinute: () => {
      let busiest = 0;
      let first = 0;
      for (const [last, time] of times.entries()) {
        while (time - (times[first] ?? time) >= 60_000) first += 1;
        busiest = Math.max(busiest, last - first + 1);
      }
      return busiest;
    },
  };
}

/** Counts the WebSocket handshakes of the page whose URL matches. */
export function countSockets(page: Page, url: RegExp): { count: () => number } {
  const state = { count: 0 };
  page.on('websocket', (socket) => {
    if (url.test(socket.url())) state.count += 1;
  });
  return { count: () => state.count };
}
