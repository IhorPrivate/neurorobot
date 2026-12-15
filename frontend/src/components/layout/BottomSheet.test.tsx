import { render, screen } from '@testing-library/react';
import { useState } from 'react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { BottomSheet } from './BottomSheet';

describe('BottomSheet', () => {
  // Red when the Escape handler is dropped, or the sheet draws while closed.
  it('T58b BottomSheet is a dialog with its title, focus inside; Escape and «Закрити» call onClose; closed renders nothing', async () => {
    const user = userEvent.setup();
    const onClose = vi.fn();
    const closed = render(
      <BottomSheet open={false} title="Вага" onClose={onClose}>
        <p>тіло</p>
      </BottomSheet>,
    );
    expect(closed.container).toBeEmptyDOMElement();
    closed.unmount();

    render(
      <BottomSheet open title="Вага" onClose={onClose}>
        <button type="button">Всередині</button>
      </BottomSheet>,
    );
    const dialog = screen.getByRole('dialog', { name: 'Вага' });
    expect(dialog.contains(document.activeElement)).toBe(true);

    await user.keyboard('{Escape}');
    expect(onClose).toHaveBeenCalledTimes(1);
    await user.click(screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE }));
    expect(onClose).toHaveBeenCalledTimes(2);
  });

  // Red when Tab leaves the dialog, or the focus is not given back to the opener.
  it('T58c Tab and Shift+Tab stay inside the dialog; closing gives the focus back to the opener', async () => {
    const user = userEvent.setup();
    const { rerender } = render(<button type="button">Відкрити</button>);
    const opener = screen.getByRole('button', { name: 'Відкрити' });
    opener.focus();
    const sheet = (open: boolean) => (
      <>
        <button type="button">Відкрити</button>
        <BottomSheet open={open} title="Вага" onClose={vi.fn()}>
          <button type="button">Всередині</button>
        </BottomSheet>
      </>
    );
    rerender(sheet(true));
    const close = screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE });
    const inner = screen.getByRole('button', { name: 'Всередині' });
    expect(close).toHaveFocus();

    await user.tab();
    expect(inner).toHaveFocus();
    await user.tab();
    expect(close).toHaveFocus();
    await user.tab({ shift: true });
    expect(inner).toHaveFocus();

    rerender(sheet(false));
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Відкрити' })).toHaveFocus();
  });

  // Red when an empty dialog lets Tab walk out.
  it('T58d Tab inside a dialog whose only focusable element is «Закрити» stays on it', async () => {
    const user = userEvent.setup();
    render(
      <>
        <button type="button">Ззовні</button>
        <BottomSheet open title="Вага" onClose={vi.fn()}>
          <p>лише текст</p>
        </BottomSheet>
      </>,
    );
    const close = screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE });

    await user.tab();

    expect(close).toHaveFocus();
  });

  // Red when focus is given back only to HTML elements: the weight editor opens from an SVG circle.
  it('T58g Escape and «Закрити» return the focus to an SVG opener', async () => {
    const user = userEvent.setup();
    function Harness() {
      const [open, setOpen] = useState(false);
      return (
        <>
          <svg>
            <circle
              role="button"
              aria-label="Вузол"
              tabIndex={0}
              r={5}
              onClick={() => {
                setOpen(true);
              }}
            />
          </svg>
          <BottomSheet
            open={open}
            title="Вага"
            onClose={() => {
              setOpen(false);
            }}
          >
            <p>тіло</p>
          </BottomSheet>
        </>
      );
    }
    render(<Harness />);
    const opener = screen.getByRole('button', { name: 'Вузол' });

    await user.click(opener);
    expect(screen.getByRole('dialog')).toBeInTheDocument();
    await user.keyboard('{Escape}');
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument();
    expect(opener).toHaveFocus();

    await user.click(opener);
    await user.click(screen.getByRole('button', { name: UI_TEXTS.COMMON.CLOSE }));
    expect(opener).toHaveFocus();
  });
});
