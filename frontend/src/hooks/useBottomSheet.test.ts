import { renderHook } from '@testing-library/react';
import type { KeyboardEvent } from 'react';
import { describe, expect, it, vi } from 'vitest';

import { useBottomSheet } from './useBottomSheet';

describe('useBottomSheet', () => {
  // Red when the focus is not given back, or an unmounted dialog (null) is treated as a new one.
  it('T58e setDialog focuses the dialog itself when nothing inside is focusable, gives the focus back on cleanup, and ignores null', () => {
    const opener = document.createElement('button');
    const dialog = document.createElement('div');
    dialog.tabIndex = -1;
    document.body.append(opener, dialog);
    opener.focus();
    const { result } = renderHook(() => useBottomSheet({ onClose: vi.fn() }));

    expect(result.current.setDialog(null)).toBeUndefined();
    const cleanup = result.current.setDialog(dialog);
    expect(dialog).toHaveFocus();
    cleanup?.();

    expect(opener).toHaveFocus();
    opener.remove();
    dialog.remove();
  });

  // Red when Tab walks out of a dialog that holds nothing focusable.
  it('T58f Tab in a dialog with nothing focusable is prevented; other keys are left alone', () => {
    const onClose = vi.fn();
    const { result } = renderHook(() => useBottomSheet({ onClose }));
    const empty = document.createElement('div');
    const press = (key: string): ReturnType<typeof vi.fn> => {
      const preventDefault = vi.fn();
      result.current.onKeyDown({ key, shiftKey: false, currentTarget: empty, preventDefault, stopPropagation: vi.fn() } as unknown as KeyboardEvent<HTMLElement>);
      return preventDefault;
    };

    expect(press('Tab')).toHaveBeenCalledTimes(1);
    expect(press('a')).not.toHaveBeenCalled();
    expect(onClose).not.toHaveBeenCalled();
  });
});
