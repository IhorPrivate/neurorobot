import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { PrimaryButton } from './PrimaryButton';

describe('PrimaryButton', () => {
  // Red when a click goes through while pending, or the reason is not tied to the button.
  it('T59a PrimaryButton with disabledReason is disabled and described by the reason; pending blocks the click', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn();
    const reasoned = render(<PrimaryButton onClick={onClick} disabledReason="Сессия на паузе">Отправить</PrimaryButton>);
    const blocked = screen.getByRole('button', { name: 'Отправить' });
    expect(blocked).toBeDisabled();
    expect(blocked).toHaveAccessibleDescription('Сессия на паузе');
    reasoned.unmount();

    render(<PrimaryButton onClick={onClick} pending>Отправить</PrimaryButton>);
    const busy = screen.getByRole('button', { name: new RegExp(`Отправить.*${UI_TEXTS.COMMON.PENDING}`) });
    await user.click(busy);

    expect(busy).toHaveAttribute('aria-busy', 'true');
    expect(onClick).not.toHaveBeenCalled();
  });

  // Red when an enabled button does not call its handler, or an empty reason disables it.
  it('T59a2 an enabled button calls onClick; an empty reason does not disable it; type and variant are passed on', async () => {
    const user = userEvent.setup();
    const onClick = vi.fn();
    render(<PrimaryButton onClick={onClick} disabledReason="" variant="danger" type="submit">Удалить</PrimaryButton>);

    const button = screen.getByRole('button', { name: 'Удалить' });
    await user.click(button);

    expect(onClick).toHaveBeenCalledTimes(1);
    expect(button).toHaveAttribute('type', 'submit');
    expect(button).toHaveAttribute('data-variant', 'danger');
  });
});
