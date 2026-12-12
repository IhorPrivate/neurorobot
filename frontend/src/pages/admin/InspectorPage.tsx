import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { InspectorAttempts } from '@/components/admin/InspectorAttempts';
import { InspectorModel } from '@/components/admin/InspectorModel';
import { InspectorReplay } from '@/components/admin/InspectorReplay';
import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { useInspectorPage } from '@/hooks/useInspectorPage';

import styles from '@/components/admin/AdminBoard.module.scss';

/** `/admin/participants/:participantId`: read-only model, versions, attempts, replay and the live attempt of one participant. */
export function InspectorPage(): ReactElement {
  const view = useInspectorPage();
  switch (view.kind) {
    case 'loading':
      return (
        <div className={styles.page}>
          <p role="status">{view.text}</p>
        </div>
      );
    case 'noSession':
      return (
        <div className={styles.page}>
          <p role="status">{view.text}</p>
          <Link className={styles.link} to={view.homePath}>
            {view.homeLabel}
          </Link>
        </div>
      );
    case 'notFound':
    case 'error':
      return (
        <div className={styles.page}>
          <p role="alert">{view.text}</p>
          <Link className={styles.link} to={view.backPath}>
            {view.backLabel}
          </Link>
        </div>
      );
    case 'ready':
      return (
        <div className={styles.page}>
          <Link className={styles.link} to={view.backPath}>
            {view.backLabel}
          </Link>
          <header className={styles.who}>
            <RobotAvatar avatar={view.avatar} size={56} />
            <div>
              <h1 className={styles.title}>{view.alias}</h1>
              <p className={styles.meta}>
                {view.robotName} · {view.status} · {view.stage}
              </p>
              <p className={styles.meta}>{view.readOnlyText}</p>
            </div>
          </header>
          {view.live === null ? null : <InspectorReplay map={view.live} />}
          <InspectorModel model={view.model} />
          <InspectorAttempts attempts={view.attempts} />
          {view.replay === null ? null : <InspectorReplay map={view.replay} controls={view.replay.controls} />}
        </div>
      );
  }
}
