import type { ReactElement } from 'react';
import { NavLink } from 'react-router';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import type { AdminNavLink } from '@/hooks/useAdminFrame';

import styles from './AdminHeader.module.scss';

/** Props of `AdminHeader`. */
export interface AdminHeaderProps {
  username: string;
  links: readonly AdminNavLink[];
  onLogout: () => void;
}

/** Header of the guarded tree: title, the two sections, the teacher's name and the logout button. */
export function AdminHeader({ username, links, onLogout }: AdminHeaderProps): ReactElement {
  return (
    <div className={styles.header}>
      <strong className={styles.title}>{ADMIN_TEXTS.FRAME.TITLE}</strong>
      <nav className={styles.nav} aria-label={ADMIN_TEXTS.FRAME.NAV}>
        {links.map((link) => (
          <NavLink key={link.to} to={link.to} end={link.end} className={styles.link ?? ''}>
            {link.label}
          </NavLink>
        ))}
      </nav>
      <span className={styles.user}>{username}</span>
      <button type="button" className={styles.logout} onClick={onLogout}>
        {ADMIN_TEXTS.FRAME.LOGOUT}
      </button>
    </div>
  );
}
