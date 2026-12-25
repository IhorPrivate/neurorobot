import type { ReactElement } from 'react';

import { UI_TEXTS } from '@/constants/uiTexts';
import type { MapSwitcherView } from '@/hooks/useAttemptPanel';

import styles from './MapSwitcher.module.scss';

/** Buttons that choose which map of a level is shown: the current one is pressed. */
export function MapSwitcher({ options, disabled, onSelect }: MapSwitcherView): ReactElement {
  return (
    <div className={styles.switcher} role="group" aria-label={UI_TEXTS.MAP.MAPS} data-testid="map-switcher">
      {options.map((option) => (
        <button
          key={option.no}
          type="button"
          className={styles.option}
          aria-pressed={option.selected}
          disabled={disabled}
          onClick={() => {
            onSelect(option.no);
          }}
        >
          {option.label}
        </button>
      ))}
    </div>
  );
}
