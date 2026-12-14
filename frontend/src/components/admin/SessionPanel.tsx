import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ConfirmDialog } from '@/components/admin/ConfirmDialog';
import { CreateSessionForm } from '@/components/admin/CreateSessionForm';
import { JoinPanel } from '@/components/admin/JoinPanel';
import { LessonTimer } from '@/components/admin/LessonTimer';
import { SessionControls } from '@/components/admin/SessionControls';
import { PrimaryButton } from '@/components/layout/PrimaryButton';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { useSessionPanel } from '@/hooks/useSessionPanel';

import styles from './SessionPanel.module.scss';

/** The session part of the teacher's home page: create form, or status, timer, controls and join panel. */
export function SessionPanel(): ReactElement {
  const { view } = useSessionPanel();
  switch (view.kind) {
    case 'loading':
      return (
        <p className={styles.state} role="status" aria-live="polite">
          {ADMIN_TEXTS.PANEL.LOADING}
        </p>
      );
    case 'error':
      return (
        <div className={styles.state} role="status" aria-live="polite">
          <p>{view.message}</p>
          {view.onRetry === null ? (
            <p>{ADMIN_TEXTS.FRAME.RELOAD}</p>
          ) : (
            <PrimaryButton variant="secondary" onClick={view.onRetry}>
              {ADMIN_TEXTS.PANEL.RETRY}
            </PrimaryButton>
          )}
        </div>
      );
    case 'none':
      return (
        <section className={styles.panel}>
          {view.notice === null ? null : (
            <p className={styles.status} role="status" aria-live="polite">
              {view.notice}
            </p>
          )}
          <CreateSessionForm {...view.form} />
        </section>
      );
    case 'ended':
      return (
        <section className={styles.panel}>
          <h2 className={styles.status}>{view.status}</h2>
          <Link className={styles.link} to={view.leaderboardPath}>
            {ADMIN_TEXTS.PANEL.FINAL_TABLE}
          </Link>
          <CreateSessionForm {...view.form} />
        </section>
      );
    case 'live':
      return (
        <section className={styles.panel}>
          <h2 className={styles.status}>{view.status}</h2>
          <LessonTimer {...view.timer} />
          <SessionControls {...view.controls} />
          <JoinPanel {...view.join} />
          <ConfirmDialog {...view.confirm} />
        </section>
      );
  }
}
