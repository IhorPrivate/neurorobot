import type { ReactElement } from 'react';

import { useLanguageSwitch } from '@/hooks/useLanguageSwitch';

import styles from './LanguageSwitch.module.scss';

/** Two buttons that choose the interface language: the current one is pressed. */
export function LanguageSwitch(): ReactElement {
  const { groupLabel, options } = useLanguageSwitch();
  return (
    <div className={styles.switch} role="group" aria-label={groupLabel} data-testid="language-switch">
      {options.map((option) => (
        <button
          key={option.language}
          type="button"
          className={styles.option}
          lang={option.language}
          aria-label={option.name}
          aria-pressed={option.current}
          onClick={option.onSelect}
        >
          {option.label}
        </button>
      ))}
    </div>
  );
}
