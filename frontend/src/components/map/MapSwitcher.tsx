import type { ReactElement } from 'react';

import { UI_TEXTS } from '@/constants/uiTexts';

import styles from './MapSwitcher.module.scss';

/** One map of the switcher. */
export interface MapOption {
  /** 0 the scored map, n the practice map n. */
  no: number;
  label: string;
  selected: boolean;
}

/** Props of `MapSwitcher`. */
export interface MapSwitcherProps {
  options: readonly MapOption[];
  /** True while a scored run is going. */
  disabled: boolean;
  /** Called with the number of the chosen map. */
  onSelect: (no: number) => void;
}

/** Buttons that choose which map of a level is shown: the current one is pressed. */
export function MapSwitcher({ options, disabled, onSelect }: MapSwitcherProps): ReactElement {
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
