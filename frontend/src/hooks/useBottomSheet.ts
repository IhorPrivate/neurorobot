import { type KeyboardEvent, useCallback, useId } from 'react';

/** Input of `useBottomSheet`. */
export interface UseBottomSheetInput {
  onClose: () => void;
}

/** View model of `BottomSheet`. */
export interface BottomSheetView {
  /** Id of the title element, for `aria-labelledby`. */
  titleId: string;
  /** Ref callback of the dialog: moves focus inside when it appears, gives it back when it goes. */
  setDialog: (element: HTMLDivElement | null) => (() => void) | undefined;
  /** Escape closes; Tab stays inside the dialog. */
  onKeyDown: (event: KeyboardEvent<HTMLElement>) => void;
}

const FOCUSABLE =
  'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])';

/**
 * Focus handling and keys of a modal sheet; the sheet exists only while it is open, so the ref
 * callback runs exactly on open and on close.
 *
 * @param input - the close callback
 * @returns ids, ref callback and keydown handler
 */
export function useBottomSheet(input: UseBottomSheetInput): BottomSheetView {
  const { onClose } = input;
  const titleId = useId();

  const setDialog = useCallback((element: HTMLDivElement | null): (() => void) | undefined => {
    if (element === null) return undefined;
    const before = document.activeElement;
    (element.querySelector<HTMLElement>(FOCUSABLE) ?? element).focus();
    return () => {
      if (before instanceof HTMLElement || before instanceof SVGElement) before.focus();
    };
  }, []);

  return {
    titleId,
    setDialog,
    onKeyDown: (event) => {
      if (event.key === 'Escape') {
        event.stopPropagation();
        onClose();
        return;
      }
      if (event.key !== 'Tab') return;
      const items = Array.from(event.currentTarget.querySelectorAll<HTMLElement>(FOCUSABLE));
      const first = items[0];
      const last = items[items.length - 1];
      if (first === undefined || last === undefined) {
        event.preventDefault();
        return;
      }
      if (event.shiftKey && document.activeElement === first) {
        event.preventDefault();
        last.focus();
      } else if (!event.shiftKey && document.activeElement === last) {
        event.preventDefault();
        first.focus();
      }
    },
  };
}
