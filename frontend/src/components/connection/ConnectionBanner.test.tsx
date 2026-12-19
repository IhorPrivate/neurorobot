import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { NETWORK_TEXTS } from '@/constants/networkTexts';

import { ConnectionBanner } from './ConnectionBanner';

describe('ConnectionBanner', () => {
  // Red when the banner renders while online and in sync, or a text differs from the specification.
  it('T51 ConnectionBanner: text per status, nothing when online and not syncing, retry button calls onRetry, aria-live polite', async () => {
    const user = userEvent.setup();
    const onRetry = vi.fn();
    const { rerender, container } = render(<ConnectionBanner status="online" syncing={false} onRetry={onRetry} />);
    expect(container).toBeEmptyDOMElement();

    rerender(<ConnectionBanner status="reconnecting" syncing={false} onRetry={onRetry} />);
    expect(screen.getByRole('status')).toHaveAttribute('aria-live', 'polite');
    expect(screen.getByRole('status')).toHaveTextContent('Зв’язок перервався. Відновлюємо…');
    expect(NETWORK_TEXTS.RECONNECTING).toBe('Зв’язок перервався. Відновлюємо…');
    await user.click(screen.getByRole('button', { name: NETWORK_TEXTS.RETRY }));
    expect(onRetry).toHaveBeenCalledTimes(1);

    rerender(<ConnectionBanner status="offline" syncing={false} onRetry={onRetry} />);
    expect(screen.getByRole('status')).toHaveTextContent('Немає інтернету. Усе збережено — продовжимо, коли зв’язок повернеться.');
    rerender(<ConnectionBanner status="connecting" syncing={false} onRetry={onRetry} />);
    expect(screen.getByRole('status')).toHaveTextContent('Підключаємося…');
    expect(screen.queryByRole('button')).not.toBeInTheDocument();
    rerender(<ConnectionBanner status="online" syncing />);
    expect(screen.getByRole('status')).toHaveTextContent('Оновлюємо дані…');
    rerender(<ConnectionBanner status="idle" syncing={false} />);
    expect(container).toBeEmptyDOMElement();
  });

  // Red when the retry button is drawn without a handler.
  it('T51b without onRetry there is no retry button even while offline', () => {
    render(<ConnectionBanner status="offline" syncing={false} />);

    expect(screen.queryByRole('button')).not.toBeInTheDocument();
  });
});
