import type { RobotState } from '@/types/scene';

/** Tabs of the player screen: map, the robot's brain, history of attempts. */
export const PLAYER_TABS = [
  { id: 'map', label: 'Карта' },
  { id: 'brain', label: 'Мозг' },
  { id: 'history', label: 'История' },
] as const;

/** Id of a player tab. */
export type PlayerTabId = (typeof PLAYER_TABS)[number]['id'];

/** Text label of every robot state; shown as text, never only as colour or animation. */
export const ROBOT_STATES = {
  IDLE: 'Ждёт',
  THINKING: 'Думает',
  MOVING: 'Едет',
  SUCCESS: 'Получилось!',
  MISTAKE: 'Нейросеть попробовала другой маршрут',
  TRAINING: 'Учится',
  PAUSED: 'Пауза',
} as const satisfies Record<RobotState, string>;

/** Russian texts of the map, replay, layout and board components. */
export const UI_TEXTS = {
  MAP: {
    WALL: 'Стена',
    HAZARD: 'Опасная зона',
    BONUS: 'Бонус',
    BONUS_TAKEN: 'Бонус собран',
    GOAL: 'Финиш',
    START: 'Старт',
    MAP_INVALID: 'Карта недоступна',
  },
  REPLAY: {
    /** Accessible name of the replay controls group. */
    CONTROLS: 'Управление повтором',
    PLAY: 'Воспроизвести',
    PAUSE: 'Пауза',
    PREV: 'Предыдущий шаг',
    NEXT: 'Следующий шаг',
    INITIAL: 'Начало',
    /** `Шаг {k} из {n}`. */
    STEP: (k: number, n: number): string => `Шаг ${String(k)} из ${String(n)}`,
  },
  COMMON: {
    CLOSE: 'Закрыть',
    PENDING: 'Подождите…',
  },
  BOARD: {
    PRELIMINARY: 'Предварительно',
    FINAL: 'Итог',
    OVERALL: 'Общий рейтинг',
    QUALITY: 'Качество',
    SPEED: 'Скорость',
    EMPTY: 'Пока нет результатов',
    COLUMN_PLACE: 'Место',
    COLUMN_PLAYER: 'Игрок',
    COLUMN_ROBOT: 'Робот',
    COLUMN_SCORE: 'Баллы',
    NO_SCORE: '—',
    QR_HINT: 'Наведите камеру телефона',
  },
  CHART: {
    MEAN_REWARD: 'Средняя награда',
    SUCCESS_RATE: 'Доля успехов',
    EPISODE: 'Эпизод',
    NO_DATA: 'Обучение ещё не началось',
  },
} as const;
