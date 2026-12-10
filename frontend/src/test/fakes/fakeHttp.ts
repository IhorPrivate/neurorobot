import { AxiosError, type AxiosInstance, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';

/** What the fake backend answers to one request. */
export interface FakeReply {
  status: number;
  data?: unknown;
  statusText?: string;
  headers?: Record<string, string>;
}

/** Decides the answer of one request; throw `networkError(config)` to simulate a dead connection. */
export type FakeHandler = (config: InternalAxiosRequestConfig) => FakeReply | Promise<FakeReply>;

/** Handle of an installed fake adapter. */
export interface FakeHttp {
  /** Every request the instance sent, in order. */
  readonly requests: InternalAxiosRequestConfig[];
  /** Puts the original adapter back. */
  restore: () => void;
}

/**
 * The error axios raises when no answer arrived.
 *
 * @param config - the request that failed
 */
export function networkError(config: InternalAxiosRequestConfig): AxiosError {
  return new AxiosError('Network Error', AxiosError.ERR_NETWORK, config);
}

/**
 * Replaces the adapter of an axios instance, so that a service test runs the real instance
 * (interceptors, status validation, error mapping) without a network.
 *
 * @param instance - the instance under test, usually `http`
 * @param handler - answers each request
 * @returns the recorded requests and `restore`
 * @example
 * const fake = fakeHttp(http, () => ({ status: 200, data: { ok: true } }));
 */
export function fakeHttp(instance: AxiosInstance, handler: FakeHandler): FakeHttp {
  const original = instance.defaults.adapter;
  const requests: InternalAxiosRequestConfig[] = [];

  instance.defaults.adapter = async (config): Promise<AxiosResponse> => {
    requests.push(config);
    const reply = await handler(config);
    const response: AxiosResponse = {
      data: reply.data,
      status: reply.status,
      statusText: reply.statusText ?? '',
      headers: reply.headers ?? {},
      config,
    };
    if (config.validateStatus?.(reply.status) ?? true) return response;
    throw new AxiosError(
      `Request failed with status code ${String(reply.status)}`,
      reply.status >= 500 ? AxiosError.ERR_BAD_RESPONSE : AxiosError.ERR_BAD_REQUEST,
      config,
      null,
      response,
    );
  };

  return {
    requests,
    restore: () => {
      if (original === undefined) delete instance.defaults.adapter;
      else instance.defaults.adapter = original;
    },
  };
}
