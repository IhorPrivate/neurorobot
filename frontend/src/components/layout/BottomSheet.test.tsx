import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { BottomSheet } from './BottomSheet';

describe('BottomSheet', () => {
  // Red when the Escape handler is dropped, or the sheet draws while closed.
  it('T58b BottomSheet is a dialog with its title, focus inside; Escape and «Закрыть» call onClose; closed renders nothing', async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const closed = render(
      <BottomSheet open={false} title="Вес" onClose={onClose}>
        <p>тело</p>
      </BottomSheet>,
    );
    expect(closed.container).toBeEmptyDOMElement();
    closed.unmount();

    render(
      <BottomSheet open title="Вес" onClose={onClose}>
        <button type="button">Внутри</button>
      </BottomSheet>,
    );
    const dialog = screen.getByRole('dialog', { name: 'Вес' });
    expect(dialog.contains(document.activeElement)).toBe(true);

    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledTimes(1);
    await user.click(screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE }));
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  // Red when Tab leaves the dialog, or the focus is not given back to the opener.
  it('T58c Tab and Shift+Tab stay inside the dialog; closing gives the focus back to the opener', async () => {
    const user = userEvent.setup();
    const { rerender } = render(<button type="button">Открыть</button>);
    const opener = screen.getByRole('button', { name: 'Открыть' });
    opener.focus();
    const sheet = (open: boolean) => (
      <>
        <button type="button">Открыть</button>
        <BottomSheet open={open} title="Вес" onClose={vi.fn()}>
          <button type="button">Внутри</button>
        </BottomSheet>
      </>
    );
    rerender(sheet(true));
    const close = screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE });
    const inner = screen.getByRole('button', { name: 'Внутри' });
    expect(close).toHaveFocus();

    await user.tab();
    expect(inner).toHaveFocus();
    await user.tab();
    expect(close).toHaveFocus();
    await user.tab({ shift: true });
    expect(inner).toHaveFocus();

    rerender(sheet(false));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Открыть' })).toHaveFocus();
  });

  // Red when an empty dialog lets Tab walk out.
  it('T58d Tab inside a dialog whose only focusable element is «Закрыть» stays on it', async () => {
    const user = userEvent.setup();
    render(
      <>
        <button type="button">Снаружи</button>
        <BottomSheet open title="Вес" onClose={vi.fn()}>
          <p>только текст</p>
        </BottomSheet>
      </>,
    );
    const close = screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE });

    await user.tab();

    expect(close).toHaveFocus();
  });
});
