import type { ReactElement } from 'react';

import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { useGuideRemote } from '@/hooks/useGuideRemote';

import styles from './GuideRemotePanel.module.scss';

/** Props of `GuideRemotePanel`: the phone's slide and the way to move it, from `useLecturerGuide`. */
export interface GuideRemotePanelProps {
  index: number;
  onIndexChange: (index: number) => void;
}

/** One status line of a view without a button. */
function StatusLine({ text }: { text: string }): ReactElement {
  return (
    <p className={styles.status} role="status" aria-live="polite" data-testid="guide-remote-status">
      {text}
    </p>
  );
}

/**
 * The projector remote in the lecturer's view: a caption, the state in words and one button that
 * shows the deck on the projector of the live session or takes it off. The button is never `disabled`
 * (focus and the keys of the deck stay where they are): while a toggle is in flight it is
 * `aria-disabled`. The hook ignores a press while any command is in flight; the group is `aria-busy` then.
 *
 * @param props - `index` the phone's 0-based slide; `onIndexChange` moves the phone to the projector's slide
 */
export function GuideRemotePanel({ index, onIndexChange }: GuideRemotePanelProps): ReactElement {
  const { view } = useGuideRemote(index, onIndexChange);
  const texts = ADMIN_TEXTS.GUIDE_REMOTE;
  const state = view.kind === 'ready' ? (view.on ? 'on' : 'off') : view.kind;
  return (
    <div
      className={styles.panel}
      role="group"
      aria-label={texts.TITLE}
      aria-busy={view.kind === 'ready' && view.busy}
      data-testid="guide-remote-panel"
      data-state={state}
    >
      <p className={styles.caption}>
        <span className={styles.title}>{texts.TITLE}</span>
        {view.kind === 'ready' && (
          <span className={styles.session}>
            {texts.SESSION} <span className={styles.code}>{view.sessionCode}</span>
          </span>
        )}
      </p>
      {view.kind === 'none' && <StatusLine text={texts.NONE} />}
      {view.kind === 'loading' && <StatusLine text={texts.LOADING} />}
      {view.kind === 'ended' && <StatusLine text={texts.ENDED} />}
      {view.kind === 'failed' && (
        <div className={styles.error}>
          <StatusLine text={view.message} />
          <button type="button" className={styles.retry} data-testid="guide-remote-retry" onClick={view.onRetry}>
            {texts.RETRY}
          </button>
        </div>
      )}
      {view.kind === 'ready' && (
        <>
          <StatusLine text={view.status} />
          <button
            type="button"
            className={styles.toggle}
            data-testid="guide-remote-toggle"
            aria-disabled={view.sending}
            onClick={view.onToggle}
          >
            {view.toggleLabel}
          </button>
          {view.error !== null && (
            <div className={styles.error}>
              <p className={styles.problem} role="alert">
                {view.error}
              </p>
              {view.onRetry !== null && (
                <button type="button" className={styles.retry} data-testid="guide-remote-retry" onClick={view.onRetry}>
                  {texts.RETRY}
                </button>
              )}
            </div>
          )}
        </>
      )}
    </div>
  );
}
