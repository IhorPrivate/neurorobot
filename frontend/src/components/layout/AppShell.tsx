import type { ReactNode } from 'react';

import styles from './AppShell.module.scss';

/** Props of `AppShell`. */
export interface AppShellProps {
  children: ReactNode;
  header?: ReactNode;
  /** Connection or pause notice above the content. */
  banner?: ReactNode;
  /** Usually a `TabBar`. */
  tabs?: ReactNode;
  /** Main action; sits in the bottom safe area. */
  action?: ReactNode;
  /** `phone`: one portrait column (default). `projector`: scene and side panel side by side. */
  variant?: 'phone' | 'projector';
}

/** Page frame: header, banner, content, tabs and the action area, as one full-height column. */
export function AppShell({ children, header, banner, tabs, action, variant = 'phone' }: AppShellProps) {
  return (
    <div className={styles.shell} data-variant={variant}>
      {header === undefined ? null : <header className={styles.header}>{header}</header>}
      {banner === undefined ? null : <div className={styles.banner}>{banner}</div>}
      <main className={styles.main}>{children}</main>
      {tabs === undefined ? null : <div className={styles.tabs}>{tabs}</div>}
      {action === undefined ? null : <div className={styles.action}>{action}</div>}
    </div>
  );
}
