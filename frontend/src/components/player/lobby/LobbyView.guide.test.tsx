import { screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import type { ReactElement } from 'react';
import { useLocation } from 'react-router';
import { describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import { renderWithPlayer } from '@/test/playerBuilders';

import { LobbyView } from './LobbyView';

vi.mock('@/services/participantService');

/** Shows where the router is and the state of the last navigation, beside the lobby. */
function Where(): ReactElement {
  const location = useLocation();
  return <p data-testid="where">{`${location.pathname} ${JSON.stringify(location.state)}`}</p>;
}

describe('LobbyView guide link', () => {
  // Red when the link is removed from the lobby, points elsewhere, or does not remember the lobby as the page to come back to.
  it('P10 the lobby has «Як грати» to /guide that passes state.from = /player/play; without a snapshot the view is still empty', async () => {
    const user = userEvent.setup();
    const lobby = renderWithPlayer(
      <>
        <LobbyView />
        <Where />
      </>,
    );

    const link = screen.getByRole('link', { name: SHELL_TEXTS.GUIDE_LINK });
    expect(link).toHaveAttribute('href', ROUTES.GUIDE);
    await user.click(link);
    expect(screen.getByTestId('where')).toHaveTextContent(`${ROUTES.GUIDE} ${JSON.stringify({ from: ROUTES.PLAYER_PLAY })}`);
    lobby.unmount();

    const empty = renderWithPlayer(<LobbyView />, { snapshot: null });
    expect(empty.container).toBeEmptyDOMElement();
    expect(screen.queryByRole('link', { name: SHELL_TEXTS.GUIDE_LINK })).not.toBeInTheDocument();
  });
});
