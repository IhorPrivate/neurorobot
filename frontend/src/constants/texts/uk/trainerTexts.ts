import type { TrainingJobStatus, TrainingStrategy, WalletReason } from '@/types';

import { plural } from '../shape';

/** Names of the three training strategies, as the specification calls them. */
export const STRATEGY_NAMES = {
  EXPLORER: 'Дослідник',
  CAUTIOUS: 'Обережний',
  REWARD_SEEKER: 'Шукач винагород',
} as const satisfies Record<TrainingStrategy, string>;

/** Why a wallet transaction happened, one text per `WalletReason`. */
export const WALLET_REASON_TEXTS = {
  START_BUDGET: 'Стартові очки',
  ATTEMPT_PARTICIPATION: 'Участь у заліковому запуску',
  FIRST_SUCCESS: 'Перший успіх',
  PERSONAL_BEST: 'Особистий рекорд',
  BONUS_COLLECTED: 'Зібрано бонус',
  TRAINING_PURCHASE: 'Купівля навчання',
  UPGRADE_PURCHASE: 'Купівля датчика',
  REFUND: 'Повернення очок',
} as const satisfies Record<WalletReason, string>;

/** Status line of a training job, one text per `TrainingJobStatus`. */
export const TRAINING_STATUS_TEXTS = {
  QUEUED: 'Навчання в черзі',
  RUNNING: 'Триває навчання',
  PAUSED: 'Навчання на паузі',
  COMPLETED: 'Навчання завершено',
  FAILED: 'Навчання не вдалося',
  CANCELLED: 'Навчання зупинено',
} as const satisfies Record<TrainingJobStatus, string>;

/** Ukrainian texts of the trainer level (stages 2 and up) and of the training panel (every stage). */
export const TRAINER_TEXTS = {
  LAB: {
    HEADING: 'Ручне налаштування ваг',
    HINT: 'Натисни на зв’язок або нейрон, щоб змінити вагу чи зсув.',
    GRAPH_TITLE: 'Схема нейромережі робота',
    SHEET_TITLE: 'Зміна параметра',
    NO_MODEL: 'Модель ще не завантажено',
    NOT_EDITABLE: 'На цьому рівні змінювати ваги вручну не можна',
    /** `Незбережених змін: {n}`. */
    DRAFT: (n: number): string => `Незбережених змін: ${String(n)}`,
    NO_DRAFT: 'Незбережених змін немає',
  },
  TRAINING: {
    HEADING: 'Навчання',
    PACKS: 'Пакет навчання',
    STRATEGIES: 'Стратегія навчання',
    START: 'Почати навчання',
    NO_PACKS: 'Пакети навчання зараз недоступні',
    NO_PACK_CHOSEN: 'Обери пакет',
    NO_STRATEGY_CHOSEN: 'Обери стратегію',
    STRATEGY_LOCKED: 'недоступна на цьому рівні',
    BUSY: 'Навчання вже триває',
    NOT_ENOUGH: 'не вистачає очок',
    /** `{n} епізодів`. */
    EPISODES_IN_PACK: (n: number): string =>
      `${String(n)} ${plural(n, { one: 'епізод', few: 'епізоди', many: 'епізодів' }, 'uk')}`,
    /** `Епізоди {done} з {total}`. */
    EPISODES: (done: number, total: number): string => `Епізоди ${String(done)} з ${String(total)}`,
    /** Progress bar label, `{n} %`. */
    PERCENT: (n: number): string => `${String(n)} %`,
    PAUSED: 'Навчання на паузі',
    /** `Навчання не вдалося — очки повернено: {n}`. */
    FAILED: (n: number): string => `Навчання не вдалося — очки повернено: ${String(n)}`,
    FAILED_NO_REFUND: 'Навчання не вдалося',
    /** Stopped because the stage closed. */
    CANCELLED: (n: number): string => `Навчання зупинено — очки повернено: ${String(n)}`,
    CANCELLED_NO_REFUND: 'Навчання зупинено',
    CHART_TITLE: 'Винагорода й успіхи під час навчання',
    NO_GUARANTEE: 'Результат не гарантовано',
    NO_GUARANTEE_NOTE: 'Робот міг навчитися краще, а міг і гірше: перевір його в заліковому запуску.',
    BEFORE_AFTER: 'Що змінилося у вагах',
    /** `Змінено значень: {n}`. */
    CHANGED: (n: number): string => `Змінено значень: ${String(n)}`,
    NOTHING_CHANGED: 'Ваги не змінилися',
    NOT_COMPARABLE: 'Ці версії не можна порівняти за вагами: у них різна кількість входів або нейронів',
    /** A COMPLETED job with fewer episodes than bought: `Навчання зупинено раніше: пройдено епізодів {done} з {total}`. */
    STOPPED_EARLY: (done: number, total: number): string =>
      `Навчання зупинено раніше: пройдено епізодів ${String(done)} з ${String(total)}`,
    CHART_LOADING: 'Завантажуємо графік навчання…',
    DIFF_GRAPH_TITLE: 'Схема робота: що змінилося після навчання',
  },
  SUMMARY: {
    HEADING: 'Підсумок навчання',
    FIRST_QUARTER: 'Частка успіхів у першій чверті епізодів',
    LAST_QUARTER: 'Частка успіхів в останній чверті епізодів',
    SUCCESS: 'Частка успіхів за все навчання',
    MEAN_STEPS: 'Середня кількість кроків',
    NO_DATA: 'немає даних',
  },
  SHOP: {
    HEADING: 'Магазин датчиків',
    EMPTY: 'Датчиків у магазині зараз немає',
    BUY: 'Купити',
    BOUGHT: 'Куплено',
    NOT_ENOUGH: 'не вистачає очок',
    NOT_AVAILABLE: 'Зараз недоступно',
    LOADING: 'Завантажуємо магазин…',
    BALANCE: 'У тебе',
  },
  VERSIONS: {
    HEADING: 'Версії моделі',
    EMPTY: 'Версій поки що немає',
    LOADING: 'Завантажуємо версії…',
    CURRENT: 'Поточна',
    ROLLBACK: 'Повернути цю версію',
    COMPARE: 'Порівняти',
    HIDE_COMPARE: 'Сховати порівняння',
    FREE: 'Повернення безкоштовне: попередні версії зберігаються.',
    COMPARE_TITLE: 'Було → стало: ця версія та поточна',
    COMPARE_GRAPH_TITLE: 'Схема робота: чим поточна версія відрізняється від обраної',
    LOADING_DIFF: 'Рахуємо різницю…',
    DIFF_ERROR: 'Не вдалося порівняти версії',
    /** `Версія {n}`. */
    REVISION: (n: number): string => `Версія ${String(n)}`,
    /** `приховані шари: 3, 2`, or `без прихованих шарів`. */
    HIDDEN: (sizes: readonly number[]): string =>
      sizes.length === 0 ? 'без прихованих шарів' : `${sizes.length === 1 ? 'прихований шар' : 'приховані шари'}: ${sizes.join(', ')}`,
    /** `входів: {n}`. */
    INPUTS: (n: number): string => `входів: ${String(n)}`,
  },
  WALLET: {
    HEADING: 'Історія очок',
    EMPTY: 'Операцій поки що немає',
    LOADING: 'Завантажуємо історію…',
    /** `Баланс: {n}`. */
    BALANCE: (n: number): string => `Баланс: ${String(n)}`,
    /** `після операції: {n}`. */
    AFTER: (n: number): string => `після операції: ${String(n)}`,
  },
  COMMON: {
    /** `{n} очко / очки / очок` with the Ukrainian plural. */
    POINTS: (n: number): string => `${String(n)} ${plural(n, { one: 'очко', few: 'очки', many: 'очок' }, 'uk')}`,
  },
} as const;
