/** Base path of every REST route, from the `servers` entry of the OpenAPI contract. */
export const API_BASE_URL = '/api/v1';

/** Path of the STOMP endpoint on the same origin, from events.md section 1. */
export const WS_PATH = '/ws';

/** Name of the readable cookie that `GET /csrf` sets, from the contract. */
export const CSRF_COOKIE_NAME = 'XSRF-TOKEN';

/** Name of the header that repeats the CSRF cookie on mutations, from the contract. */
export const CSRF_HEADER_NAME = 'X-XSRF-TOKEN';

