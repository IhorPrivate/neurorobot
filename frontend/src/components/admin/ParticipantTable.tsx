import type { ReactElement } from 'react';
import { Link } from 'react-router';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { useParticipantTable } from '@/hooks/useParticipantTable';

import styles from './ParticipantTable.module.scss';

const T = ADMIN_BOARD_TEXTS.TABLE;

/** Live table of the session's participants: status, presence, stage, attempts, activity, score and the model link. */
export function ParticipantTable(): ReactElement {
  const view = useParticipantTable();
  return (
    <section className={styles.section} aria-label={view.title}>
      <div className={styles.scroll}>
        <table className={styles.table}>
          <caption className={styles.caption}>{view.title}</caption>
          <thead>
            <tr>
              <th scope="col">{T.COLUMN_PLAYER}</th>
              <th scope="col">{T.COLUMN_ROBOT}</th>
              <th scope="col">{T.COLUMN_STATUS}</th>
              <th scope="col">{T.COLUMN_PRESENCE}</th>
              <th scope="col">{T.COLUMN_STAGE}</th>
              <th scope="col" className={styles.number}>
                {T.COLUMN_ATTEMPTS}
              </th>
              <th scope="col">{T.COLUMN_ACTIVITY}</th>
              <th scope="col" className={styles.number}>
                {T.COLUMN_SCORE}
              </th>
              <th scope="col">{T.COLUMN_MODEL}</th>
            </tr>
          </thead>
          <tbody>
            {view.empty ? (
              <tr>
                <td colSpan={9} className={styles.empty}>
                  {view.emptyText}
                </td>
              </tr>
            ) : (
              view.rows.map((row) => (
                <tr key={row.key}>
                  <th scope="row">{row.alias}</th>
                  <td>{row.robotName}</td>
                  <td>{row.status}</td>
                  <td className={styles.presence} data-online={row.online}>
                    {row.presence}
                  </td>
                  <td>{row.stage}</td>
                  <td className={styles.number}>{row.attempts}</td>
                  <td>{row.activity}</td>
                  <td className={styles.number}>{row.score}</td>
                  <td>
                    <Link className={styles.link} to={row.inspectorPath} aria-label={row.inspectorLabel}>
                      {T.MODEL_LINK}
                    </Link>
                  </td>
                </tr>
              ))
            )}
          </tbody>
        </table>
      </div>
    </section>
  );
}
