import { act, render, type RenderResult, waitFor } from '@testing-library/react';
import { type ReactElement, type ReactNode } from 'react';
import { MemoryRouter, Route, Routes } from 'react-router';
import { expect, vi } from 'vitest';

import { AdminContext, type AdminContextValue } from '@/context/AdminContext';
import { AdminScopeContext, type AdminScopeValue, type AdminSignal } from '@/context/AdminScopeContext';
import { ConnectionProvider, type ConnectionContextValue } from '@/context/ConnectionContext';
import { AdminRoutes } from '@/routes/AdminRoutes';
import { getAdminMe } from '@/services/authService';
import { getAdminDashboard, listAdminSessions } from '@/services/sessionService';
import { listWorlds } from '@/services/worldService';
import { aDashboard, aMe, aSummary, aWorldSummary } from '@/test/adminBuilders';
import { type FakeRealtimeClient, lastFakeClient } from '@/test/fakes/fakeRealtime';
import type { AdminDashboard } from '@/types';

/** Where `AppRoutes` mounts the tree; renders `AdminRoutes` under a `MemoryRouter` at `path`. */
export function renderAdmin(path: string, state?: unknown): RenderResult {
  return render(
    <MemoryRouter initialEntries={[{ pathname: path, state: state ?? null }]}>
      <Routes>
        <Route path="/admin/*" element={<AdminRoutes />} />
      </Routes>
    </MemoryRouter>,
  );
}

/** An `AdminContextValue` with spies; the dashboard is `aDashboard()` unless given (null for none). */
export function anAdminContext(overrides: Partial<AdminContextValue> = {}): AdminContextValue {
  return {
    admin: aMe(),
    dashboard: aDashboard(),
    loading: false,
    error: null,
    dispatch: vi.fn(),
    refresh: vi.fn(() => Promise.resolve()),
    ...overrides,
  };
}

/** A `ConnectionContextValue` that is online, with spies. */
export function aConnection(overrides: Partial<ConnectionContextValue> = {}): ConnectionContextValue {
  return { status: 'online', syncing: false, lastSyncAt: null, resync: vi.fn(() => Promise.resolve()), noteVersions: vi.fn(), ...overrides };
}

/** A scope whose `subscribe` is real: `emit` reaches the registered listeners. */
export interface ScopeHarness {
  value: AdminScopeValue;
  emit: (signal: AdminSignal) => void;
  listeners: () => number;
}

/** Builds a scope; `value` fields can be overridden. */
export function aScope(overrides: Partial<AdminScopeValue> = {}): ScopeHarness {
  const listeners = new Set<(signal: AdminSignal) => void>();
  const value: AdminScopeValue = {
    sessions: { sessions: [], live: null, create: vi.fn(), loading: false, pending: false, error: null },
    sessionId: 's1',
    screenLink: null,
    setScreenLink: vi.fn(),
    subscribe: (listener) => {
      listeners.add(listener);
      return () => {
        listeners.delete(listener);
      };
    },
    ...overrides,
  };
  return {
    value,
    emit: (signal) => {
      listeners.forEach((l) => {
        l(signal);
      });
    },
    listeners: () => listeners.size,
  };
}

/** Options of `adminWrapper`. */
export interface AdminWrapperOptions {
  context?: AdminContextValue;
  scope?: AdminScopeValue;
  connection?: ConnectionContextValue;
}

/** A `renderHook` wrapper that supplies the admin, scope and connection contexts as given. */
export function adminWrapper({ context = anAdminContext(), scope = aScope().value, connection = aConnection() }: AdminWrapperOptions = {}) {
  return function Wrapper({ children }: { children: ReactNode }): ReactElement {
    return (
      <AdminContext value={context}>
        <AdminScopeContext value={scope}>
          <ConnectionProvider value={connection}>{children}</ConnectionProvider>
        </AdminScopeContext>
      </AdminContext>
    );
  };
}

/** A promise settled by hand, to hold an answer back. */
export function deferred<T>(): { promise: Promise<T>; resolve: (value: T) => void; reject: (error: unknown) => void } {
  let resolve!: (value: T) => void; // assigned synchronously by the executor
  let reject!: (error: unknown) => void; // assigned synchronously by the executor
  const promise = new Promise<T>((res, rej) => {
    resolve = res;
    reject = rej;
  });
  return { promise, resolve, reject };
}

/**
 * Logs the teacher in, serves `dashboard` for its session, renders `AdminRoutes` at `path` and brings the socket online.
 * The calling file mocks the auth, session and world services and `createRealtimeClient`.
 *
 * @param dashboard - what the server answers for its session
 * @param path - where to open the tree
 * @returns the fake client of the admin socket and the dashboard answer that is served next (change it with `serve`)
 */
export async function openAdmin(dashboard: AdminDashboard, path = '/admin'): Promise<{ client: FakeRealtimeClient; serve: (next: AdminDashboard) => void }> {
  let current = dashboard;
  vi.mocked(getAdminMe).mockResolvedValue(aMe());
  vi.mocked(listWorlds).mockResolvedValue({ items: [aWorldSummary()] });
  vi.mocked(listAdminSessions).mockResolvedValue({ items: [aSummary(dashboard.session)] });
  vi.mocked(getAdminDashboard).mockImplementation(() => Promise.resolve(current));
  renderAdmin(path);
  await waitFor(() => { expect(lastFakeClient()).toBeDefined(); });
  const client = lastFakeClient();
  act(() => { client.setStatus('online'); });
  return {
    client,
    serve: (next) => {
      current = next;
    },
  };
}
