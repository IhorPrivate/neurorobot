import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { FEATURE } from '@/constants/features';

import { PagePlaceholder } from './PagePlaceholder';

describe('PagePlaceholder', () => {
  it('shows the heading and the branch that builds the page', () => {
    render(<PagePlaceholder title="Join a session" owner={FEATURE.PLAYER_APP} />);

    expect(screen.getByRole('heading', { level: 1, name: 'Join a session' })).toBeInTheDocument();
    expect(screen.getByRole('main')).toHaveTextContent('feature/13-player-app');
  });
});
