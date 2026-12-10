import type { ReactElement } from 'react';

import { NETWORK_TEXTS } from '@/constants/networkTexts';
import { useWeightEditorView } from '@/hooks/useWeightEditorView';
import type { WeightEditorProps } from '@/types/network';

import styles from './WeightEditor.module.scss';

/** Slider, save and discard for one weight or bias; the math of the decision on request. */
export function WeightEditor(props: WeightEditorProps): ReactElement {
  const view = useWeightEditorView(props);

  return (
    <section className={styles.editor} aria-label={view.title} aria-busy={view.pending}>
      <h3 className={styles.title}>{view.title}</h3>
      <p className={styles.value} data-sign={view.signKey}>
        <output aria-live="polite">
          {view.valueText} ({view.signText})
        </output>
      </p>
      <label className={styles.slider}>
        <span className={styles.visuallyHidden}>{view.title}</span>
        <input
          type="range"
          min={view.min}
          max={view.max}
          step={view.step}
          value={view.value}
          disabled={view.sliderDisabled}
          onChange={view.onSlide}
        />
      </label>
      <p className={styles.range}>{view.rangeText}</p>
      {view.disabledReason !== null && (
        <p className={styles.reason} role="note">
          {view.disabledReason}
        </p>
      )}
      {view.pending && (
        <p className={styles.reason}>
          {view.pendingText}
        </p>
      )}
      {view.error !== null && (
        <p className={styles.error} role="alert">
          {view.error}
        </p>
      )}
      <button type="button" className={styles.toggle} aria-expanded={view.showMath} onClick={view.onToggleMath}>
        {view.mathToggleText}
      </button>
      {view.showMath && (
        <div className={styles.math}>
          {view.noTrace ? (
            <p>{view.noTraceText}</p>
          ) : (
            <>
              <dl className={styles.rows}>
                {view.mathRows.map((row) => (
                  <div key={row.label} className={styles.row}>
                    <dt>{row.label}</dt>
                    <dd>{row.value}</dd>
                  </div>
                ))}
              </dl>
              {view.mathLine !== null && <p className={styles.line}>{view.mathLine}</p>}
            </>
          )}
        </div>
      )}
      <div className={styles.actions}>
        <button type="button" className={styles.secondary} disabled={view.discardDisabled} onClick={props.onDiscard}>
          {NETWORK_TEXTS.DISCARD}
        </button>
        <button type="button" className={styles.primary} disabled={view.saveDisabled} onClick={props.onCommit}>
          {NETWORK_TEXTS.SAVE}
        </button>
      </div>
    </section>
  );
}
