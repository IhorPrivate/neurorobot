import { render, screen } from '@testing-library/react';
import { afterEach, describe, expect, it } from 'vitest';

import { App } from './App';

afterEach(() => {
  window.history.replaceState(null, '', '/');
});

describe('App', () => {
  it('starts at / and lands on the join page of the player tree', async () => {
    window.history.replaceState(null, '', '/');

    render(<App />);

    expect(await screen.findByRole('heading', { level: 1, name: 'Join a session' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/player/join');
  });

  it('opens the projector page of a screen link', async () => {
    window.history.replaceState(null, '', '/screen/0b6f6b8e-9f0c-4f0e-8a51-2f3a5c1d7e90#token=abc');

    render(<App />);

    expect(await screen.findByRole('heading', { level: 1, name: 'NeuroRobot' })).toBeInTheDocument();
  });
});
