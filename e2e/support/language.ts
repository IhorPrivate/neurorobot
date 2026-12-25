/*
 * Language helpers of the suite (feature 19). The interface language is chosen by the `lang` query parameter of a
 * page address or by a stored choice (`localStorage['neurorobot.language']`); the default is Ukrainian.
 * The texts below are copied from frontend/src/constants/texts/{uk,en}/*.ts (e2e never imports `frontend/src`).
 */

/** The two interface languages. */
export type Lang = 'uk' | 'en';

/** The languages in the order of the language switch. */
export const LANGS: readonly Lang[] = ['uk', 'en'];

/** The key of the stored language in `localStorage`. */
export const LANGUAGE_STORAGE_KEY = 'neurorobot.language';

/**
 * The path with `lang=<lang>` set; the rest of the query and the `#fragment` stay as they were.
 *
 * @param path - a path with an optional query and fragment, for example `/screen/1#token=t`
 * @param lang - the interface language
 * @returns the path, query and fragment with `lang` set
 */
export function withLang(path: string, lang: Lang): string {
  const url = new URL(path, 'http://localhost');
  url.searchParams.set('lang', lang);
  return `${url.pathname}${url.search}${url.hash}`;
}

/** The name of a language on its switch button: the accessible name of the button. */
export const LANGUAGE_NAMES: Readonly<Record<Lang, string>> = { uk: 'Українська', en: 'English' };

/** Ukrainian texts of the robotics world, by manifest key (`WORLD_TEXTS.robotics` of the Ukrainian dictionary); English shows the server texts. */
export const WORLD_UK = {
  observations: {
    wall_ahead: 'Стіна попереду',
    goal_ahead: 'Фініш попереду',
    goal_left: 'Фініш ліворуч',
    goal_right: 'Фініш праворуч',
    hazard_ahead: 'Небезпека попереду',
    bonus_side: 'Бонус поруч',
  } as Readonly<Record<string, string>>,
  actions: {
    MOVE_FORWARD: 'Вперед',
    MOVE_LEFT: 'Ліворуч',
    MOVE_RIGHT: 'Праворуч',
  } as Readonly<Record<string, string>>,
  /** `strategyDescriptions`: the text the strategy radio shows under its name. */
  strategies: {
    EXPLORER: 'Частіше й довше пробує випадкові кроки. Бачить більше ситуацій, але під час навчання робить більше помилок.',
    CAUTIOUS:
      'Зіткнення та небезпечні зони під час навчання обходяться щонайменше вдвічі дорожче. Вчиться триматися подалі від ризику; маршрут може стати довшим.',
    REWARD_SEEKER: 'Бонуси під час навчання вартують утричі більше. Вчиться збирати їх, іноді ціною довшого маршруту.',
  } as Readonly<Record<string, string>>,
  /** Titles of the shop items (`items`), by item key. */
  items: {
    'train.demo': 'Демонстраційне навчання',
    'train.starter': 'Стартове навчання',
    'train.small': 'Коротке навчання',
    'train.medium': 'Навчання',
    'train.large': 'Довге навчання',
    'sensor.hazard_ahead': 'Датчик небезпеки',
    'sensor.bonus_side': 'Датчик бонусів',
  } as Readonly<Record<string, string>>,
};

/** The Ukrainian text of a world element; throws when the dictionary has no such key. */
export function worldTitleUk(kind: keyof typeof WORLD_UK, key: string): string {
  const title = WORLD_UK[kind][key];
  if (title === undefined) throw new Error(`no Ukrainian title of ${kind} ${key}`);
  return title;
}
