import { type KeyboardEvent, useId, useRef } from 'react';

/** Input of `useTabBar`. */
export interface UseTabBarInput {
  tabs: ReadonlyArray<{ id: string; label: string; badge?: string }>;
  activeId: string;
  onSelect: (id: string) => void;
}

/** One tab as the component draws it. */
export interface TabView {
  id: string;
  /** DOM id of the tab button, for `aria-labelledby` of a panel. */
  domId: string;
  label: string;
  badge: string | null;
  selected: boolean;
  tabIndex: 0 | -1;
  onClick: () => void;
  /** Ref callback registering the button for arrow-key focus. */
  setRef: (element: HTMLButtonElement | null) => void;
}

/** View model of `TabBar`. */
export interface TabBarView {
  tabs: TabView[];
  /** Keydown handler of the tablist: arrows, Home and End move the selection and the focus. */
  onKeyDown: (event: KeyboardEvent<HTMLElement>) => void;
}

/**
 * Roving tab index and arrow-key navigation of a tablist (automatic activation).
 *
 * @param input - tabs, active id and the select callback
 * @returns the tabs with their ARIA state and the keydown handler
 */
export function useTabBar(input: UseTabBarInput): TabBarView {
  const { tabs, activeId, onSelect } = input;
  const elements = useRef(new Map<string, HTMLButtonElement>());
  // Unique per tab bar: two bars on one page must not repeat DOM ids.
  const prefix = useId();
  const found = tabs.findIndex((tab) => tab.id === activeId);
  const current = Math.max(found, 0);

  const move = (to: number): void => {
    const target = tabs[(to + tabs.length) % tabs.length];
    if (target === undefined) return;
    onSelect(target.id);
    elements.current.get(target.id)?.focus();
  };

  return {
    tabs: tabs.map((tab, i) => ({
      id: tab.id,
      domId: `${prefix}tab-${tab.id}`,
      label: tab.label,
      badge: tab.badge ?? null,
      selected: i === current,
      tabIndex: i === current ? 0 : -1,
      onClick: () => {
        onSelect(tab.id);
      },
      setRef: (element) => {
        if (element === null) elements.current.delete(tab.id);
        else elements.current.set(tab.id, element);
      },
    })),
    onKeyDown: (event) => {
      switch (event.key) {
        case 'ArrowRight':
        case 'ArrowDown':
          event.preventDefault();
          move(current + 1);
          break;
        case 'ArrowLeft':
        case 'ArrowUp':
          event.preventDefault();
          move(current - 1);
          break;
        case 'Home':
          event.preventDefault();
          move(0);
          break;
        case 'End':
          event.preventDefault();
          move(tabs.length - 1);
          break;
        default:
          break;
      }
    },
  };
}
