import type { RobotState } from '@/types/scene';

/** Tab labels of the player screen: map, the robot's brain, history of attempts. */
export const PLAYER_TAB_LABELS = { map: 'Карта', brain: 'Мозок', history: 'Історія' } as const;

/** Text label of every robot state; shown as text, never only as colour or animation. */
export const ROBOT_STATES = {
  IDLE: 'Чекає',
  THINKING: 'Думає',
  MOVING: 'Їде',
  SUCCESS: 'Вийшло!',
  MISTAKE: 'Нейромережа спробувала інший маршрут',
  TRAINING: 'Навчається',
  PAUSED: 'Пауза',
} as const satisfies Record<RobotState, string>;

/** Ukrainian texts of the map, replay, layout and board components. */
export const UI_TEXTS = {
  MAP: {
    WALL: 'Стіна',
    HAZARD: 'Небезпечна зона',
    BONUS: 'Бонус',
    BONUS_TAKEN: 'Бонус зібрано',
    GOAL: 'Фініш',
    START: 'Старт',
    MAP_INVALID: 'Карта недоступна',
    GOAL_ZONE: 'Зона датчиків фінішу',
    MAPS: 'Карти рівня',
    SCORED_MAP: 'Залікова',
    /** `Навчальна {n}`. */
    PRACTICE_MAP: (n: number): string => `Навчальна ${String(n)}`,
    PRACTICE_NOTE: 'Робот тренується на цій карті. Заліковий запуск іде на залікову карту.',
  },
  REPLAY: {
    /** Accessible name of the replay controls group. */
    CONTROLS: 'Керування повтором',
    PLAY: 'Відтворити',
    PAUSE: 'Пауза',
    PREV: 'Попередній крок',
    NEXT: 'Наступний крок',
    INITIAL: 'Початок',
    /** `Крок {k} з {n}`. */
    STEP: (k: number, n: number): string => `Крок ${String(k)} з ${String(n)}`,
  },
  COMMON: {
    CLOSE: 'Закрити',
    PENDING: 'Хвилинку…',
    LOADING: 'Завантаження…',
  },
  LANGUAGE: {
    GROUP: 'Мова інтерфейсу',
  },
  NOT_FOUND: {
    TITLE: 'Сторінку не знайдено',
    TEXT: 'За цією адресою нічого немає.',
    JOIN_LINK: 'Приєднатися до заняття',
  },
  BOARD: {
    PRELIMINARY: 'Попередньо',
    FINAL: 'Підсумок',
    OVERALL: 'Загальний рейтинг',
    QUALITY: 'Якість',
    SPEED: 'Швидкість',
    EMPTY: 'Поки що немає результатів',
    COLUMN_PLACE: 'Місце',
    COLUMN_PLAYER: 'Гравець',
    COLUMN_ROBOT: 'Робот',
    COLUMN_SCORE: 'Бали',
    NO_SCORE: '—',
    QR_HINT: 'Наведіть камеру телефона',
  },
  CHART: {
    MEAN_REWARD: 'Середня винагорода',
    SUCCESS_RATE: 'Частка успіхів',
    EPISODE: 'Епізод',
    NO_DATA: 'Навчання ще не почалося',
  },
} as const;
