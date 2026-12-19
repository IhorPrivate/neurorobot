import type { ReactElement } from 'react';
import { NavLink } from 'react-router';

import { LanguageSwitch } from '@/components/ui/LanguageSwitch';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { AdminNavLink } from '@/hooks/useAdminFrame';

import styles from './AdminHeader.module.scss';

/** Props of `AdminHeader`. */
export interface AdminHeaderProps {
  username: string;
  links: readonly AdminNavLink[];
  onLogout: () => void;
  /** Why the last logout failed, shown beside the button; null when it did not. */
  logoutError?: string | null;
}

/** Header of the guarded tree: title, the two sections, the teacher's name, the language switch and the logout button. */
export function AdminHeader({ username, links, onLogout, logoutError = null }: AdminHeaderProps): ReactElement {
  return (
    <div className={styles.header}>
      <strong className={styles.title}>{ADMIN_TEXTS.FRAME.TITLE}</strong>
      <nav className={styles.nav} aria-label={ADMIN_TEXTS.FRAME.NAV}>
        {links.map((link) => (
          <NavLink key={link.to} to={link.to} end={link.end} className={() => styles.link}>
            {link.label}
          </NavLink>
        ))}
      </nav>
      <span className={styles.user}>{username}</span>
      <LanguageSwitch />
      <button type="button" className={styles.logout} onClick={onLogout}>
        {ADMIN_TEXTS.FRAME.LOGOUT}
      </button>
      <span className={styles.error} role="status" aria-live="polite">
        {logoutError}
      </span>
    </div>
  );
}
