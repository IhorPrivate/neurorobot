import type { TrainingJobStatus, TrainingStrategy, WalletReason } from '@/types';

/** Names of the three training strategies, as the specification calls them. */
export const STRATEGY_NAMES = {
  EXPLORER: 'Исследователь',
  CAUTIOUS: 'Осторожный',
  REWARD_SEEKER: 'Ориентированный на награду',
} as const satisfies Record<TrainingStrategy, string>;

/** Why a wallet transaction happened, one text per `WalletReason`. */
export const WALLET_REASON_TEXTS = {
  START_BUDGET: 'Стартовые очки',
  ATTEMPT_PARTICIPATION: 'Участие в зачёте',
  FIRST_SUCCESS: 'Первый успех',
  PERSONAL_BEST: 'Личный рекорд',
  BONUS_COLLECTED: 'Собран бонус',
  TRAINING_PURCHASE: 'Покупка обучения',
  UPGRADE_PURCHASE: 'Покупка датчика',
  REFUND: 'Возврат очков',
} as const satisfies Record<WalletReason, string>;

/** Status line of a training job, one text per `TrainingJobStatus`. */
export const TRAINING_STATUS_TEXTS = {
  QUEUED: 'Обучение в очереди',
  RUNNING: 'Идёт обучение',
  PAUSED: 'Обучение на паузе',
  COMPLETED: 'Обучение завершено',
  FAILED: 'Обучение не удалось',
  CANCELLED: 'Обучение остановлено',
} as const satisfies Record<TrainingJobStatus, string>;

/** Russian texts of the trainer level (stage 2) and of the training panel (stages 1 and 2). */
export const TRAINER_TEXTS = {
  LAB: {
    HEADING: 'Ручная настройка весов',
    HINT: 'Нажми на связь или нейрон, чтобы изменить вес или смещение.',
    GRAPH_TITLE: 'Схема нейросети робота',
    SHEET_TITLE: 'Изменение параметра',
    NO_MODEL: 'Модель ещё не загружена',
    NOT_EDITABLE: 'На этом этапе веса вручную менять нельзя',
    /** `Несохранённых изменений: {n}`. */
    DRAFT: (n: number): string => `Несохранённых изменений: ${String(n)}`,
    NO_DRAFT: 'Несохранённых изменений нет',
  },
  TRAINING: {
    HEADING: 'Обучение',
    PACKS: 'Пакет обучения',
    STRATEGIES: 'Стратегия обучения',
    START: 'Начать обучение',
    NO_PACKS: 'Пакеты обучения сейчас недоступны',
    NO_PACK_CHOSEN: 'Выбери пакет',
    NO_STRATEGY_CHOSEN: 'Выбери стратегию',
    STRATEGY_LOCKED: 'недоступна на этом этапе',
    BUSY: 'Обучение уже идёт',
    NOT_ENOUGH: 'не хватает очков',
    /** `{n} эпизодов`. */
    EPISODES_IN_PACK: (n: number): string => `${String(n)} ${pluralEpisodes(n)}`,
    /** `Эпизоды {done} из {total}`. */
    EPISODES: (done: number, total: number): string => `Эпизоды ${String(done)} из ${String(total)}`,
    /** Progress bar label, `{n} %`. */
    PERCENT: (n: number): string => `${String(n)} %`,
    PAUSED: 'Обучение на паузе',
    /** `Обучение не удалось — очки возвращены: {n}`. */
    FAILED: (n: number): string => `Обучение не удалось — очки возвращены: ${String(n)}`,
    FAILED_NO_REFUND: 'Обучение не удалось',
    /** Stopped because the stage closed. */
    CANCELLED: (n: number): string => `Обучение остановлено — очки возвращены: ${String(n)}`,
    CANCELLED_NO_REFUND: 'Обучение остановлено',
    CHART_TITLE: 'Награда и успехи по ходу обучения',
    NO_GUARANTEE: 'Результат не гарантирован',
    NO_GUARANTEE_NOTE: 'Робот мог научиться лучше, а мог и хуже: проверь его в зачёте.',
    BEFORE_AFTER: 'Что изменилось в весах',
    /** `Изменено значений: {n}`. */
    CHANGED: (n: number): string => `Изменено значений: ${String(n)}`,
    NOTHING_CHANGED: 'Веса не изменились',
    NOT_COMPARABLE: 'Эти версии сравнить по весам нельзя: у них разное число входов или нейронов',
    /** A COMPLETED job with fewer episodes than bought: `Обучение остановлено раньше: {done} из {total} эпизодов`. */
    STOPPED_EARLY: (done: number, total: number): string =>
      `Обучение остановлено раньше: пройдено эпизодов ${String(done)} из ${String(total)}`,
    CHART_LOADING: 'Загружаем график обучения…',
    DIFF_GRAPH_TITLE: 'Схема робота: что изменилось после обучения',
  },
  SUMMARY: {
    HEADING: 'Итог обучения',
    FIRST_QUARTER: 'Доля успехов в первой четверти эпизодов',
    LAST_QUARTER: 'Доля успехов в последней четверти эпизодов',
    SUCCESS: 'Доля успехов за всё обучение',
    MEAN_STEPS: 'Среднее число шагов',
    NO_DATA: 'нет данных',
  },
  SHOP: {
    HEADING: 'Магазин датчиков',
    EMPTY: 'Датчиков в магазине сейчас нет',
    BUY: 'Купить',
    BOUGHT: 'Куплено',
    NOT_ENOUGH: 'не хватает очков',
    NOT_AVAILABLE: 'Сейчас недоступно',
    LOADING: 'Загружаем магазин…',
    BALANCE: 'У тебя',
  },
  VERSIONS: {
    HEADING: 'Версии модели',
    EMPTY: 'Версий пока нет',
    LOADING: 'Загружаем версии…',
    CURRENT: 'Текущая',
    ROLLBACK: 'Вернуть эту версию',
    COMPARE: 'Сравнить',
    HIDE_COMPARE: 'Скрыть сравнение',
    FREE: 'Возврат бесплатный: прежние версии сохраняются.',
    COMPARE_TITLE: 'Было → стало: эта версия и текущая',
    COMPARE_GRAPH_TITLE: 'Схема робота: чем текущая версия отличается от выбранной',
    LOADING_DIFF: 'Считаем разницу…',
    DIFF_ERROR: 'Не удалось сравнить версии',
    /** `Версия {n}`. */
    REVISION: (n: number): string => `Версия ${String(n)}`,
    /** `Скрытые слои: 3, 2`, or `без скрытых слоёв`. */
    HIDDEN: (sizes: readonly number[]): string =>
      sizes.length === 0 ? 'без скрытых слоёв' : `скрытые слои: ${sizes.join(', ')}`,
    /** `Входов: {n}`. */
    INPUTS: (n: number): string => `входов: ${String(n)}`,
  },
  WALLET: {
    HEADING: 'История очков',
    EMPTY: 'Операций пока нет',
    LOADING: 'Загружаем историю…',
    /** `Баланс: {n}`. */
    BALANCE: (n: number): string => `Баланс: ${String(n)}`,
    /** `после операции: {n}`. */
    AFTER: (n: number): string => `после операции: ${String(n)}`,
  },
  COMMON: {
    /** `{n} очк.` with the right Russian plural. */
    POINTS: (n: number): string => `${String(n)} ${pluralPoints(n)}`,
  },
} as const;

/** Russian plural of "очко" for a count. */
function pluralPoints(n: number): string {
  const tail = Math.abs(n) % 100;
  const last = tail % 10;
  if (tail >= 11 && tail <= 14) return 'очков';
  if (last === 1) return 'очко';
  if (last >= 2 && last <= 4) return 'очка';
  return 'очков';
}

/** Russian plural of "эпизод" for a count. */
function pluralEpisodes(n: number): string {
  const tail = Math.abs(n) % 100;
  const last = tail % 10;
  if (tail >= 11 && tail <= 14) return 'эпизодов';
  if (last === 1) return 'эпизод';
  if (last >= 2 && last <= 4) return 'эпизода';
  return 'эпизодов';
}
