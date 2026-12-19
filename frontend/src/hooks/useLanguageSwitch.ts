import { UI_TEXTS } from '@/constants/uiTexts';
import { LANGUAGE, LANGUAGE_LABELS, LANGUAGES, type Language, switchLanguage } from '@/utils/language';

/** One button of the language switch. */
export interface LanguageOptionView {
  language: Language;
  /** Short text of the button. */
  label: string;
  /** Full name of the language, the accessible name of the button. */
  name: string;
  /** True for the language of this page; its `onSelect` does nothing. */
  current: boolean;
  onSelect: () => void;
}

/** View model of the language switch. */
export interface UseLanguageSwitchResult {
  /** Accessible name of the group of buttons. */
  groupLabel: string;
  /** Ukrainian first, then English. */
  options: readonly LanguageOptionView[];
}

/**
 * Options of the language switch; choosing another language stores it and reloads the page with `?lang=`.
 *
 * @returns the group label and one option per language
 */
export function useLanguageSwitch(): UseLanguageSwitchResult {
  return {
    groupLabel: UI_TEXTS.LANGUAGE.GROUP,
    options: LANGUAGES.map((language) => ({
      language,
      label: LANGUAGE_LABELS[language].short,
      name: LANGUAGE_LABELS[language].name,
      current: language === LANGUAGE,
      onSelect: () => {
        switchLanguage(language);
      },
    })),
  };
}
