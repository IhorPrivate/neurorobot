import { useTabBar } from '@/hooks/useTabBar';

import styles from './TabBar.module.scss';

/** One tab of a `TabBar`. */
export interface TabItem {
  id: string;
  label: string;
  /** Short mark next to the label, for example a count. */
  badge?: string;
}

/** Props of `TabBar`. */
export interface TabBarProps {
  tabs: readonly TabItem[];
  activeId: string;
  onSelect: (id: string) => void;
  /** Accessible name of the tablist. */
  label: string;
}

/** Tab strip with arrow-key navigation; the consumer renders the panel of the active tab. */
export function TabBar({ tabs, activeId, onSelect, label }: TabBarProps) {
  const view = useTabBar({ tabs, activeId, onSelect });
  return (
    <div className={styles.tabs} role="tablist" aria-label={label} onKeyDown={view.onKeyDown}>
      {view.tabs.map((tab) => (
        <button
          key={tab.id}
          id={tab.domId}
          ref={tab.setRef}
          type="button"
          role="tab"
          className={styles.tab}
          aria-selected={tab.selected}
          tabIndex={tab.tabIndex}
          onClick={tab.onClick}
        >
          {tab.label}
          {tab.badge === null ? null : <span className={styles.badge}>{tab.badge}</span>}
        </button>
      ))}
    </div>
  );
}
