import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router';
import { describe, expect, it } from 'vitest';

import { GuideEntryLink } from './GuideEntryLink';

function Probe() {
  const state: unknown = useLocation().state;
  const from = typeof state === 'object' && state !== null && 'from' in state ? String(state.from) : 'none';
  return <p data-testid="from">{from}</p>;
}

describe('GuideEntryLink', () => {
  // Red when the link carries no `state`: the deck's exit would not lead back to the join page.
  it('D24 is a link with href and name; a click lands on a probe route that reads state.from', async () => {
    const user = userEvent.setup();
    render(
      <MemoryRouter initialEntries={['/player/join?code=ABC234']}>
        <Routes>
          <Route path="/player/join" element={<GuideEntryLink to="/guide" label="Як грати" />} />
          <Route path="/guide" element={<Probe />} />
        </Routes>
      </MemoryRouter>,
    );
    const link = screen.getByRole('link', { name: 'Як грати' });
    expect(link).toHaveAttribute('href', '/guide');

    await user.click(link);

    expect(screen.getByTestId('from')).toHaveTextContent('/player/join?code=ABC234');
  });
});
