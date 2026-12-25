/** Ukrainian texts of the projector page (`/screen/:sessionId`). */
export const SCREEN_TEXTS = {
  TITLE: 'NeuroRobot',
  CONNECTING: 'Підключаємо екран…',
  NOT_CONNECTED: 'Екран не підключено або посилання застаріло. Відкрийте актуальне посилання для проєктора в панелі вчителя.',
  TOKEN_INVALID:
    'Посилання для проєктора недійсне: вчитель міг видати нове. Відкрийте актуальне посилання в панелі вчителя.',
  NOT_FOUND: 'Заняття не знайдено або вже видалено.',
  WAITING: 'Чекаємо на початок заняття',
  JOIN_HINT: 'Відскануйте QR-код або відкрийте посилання й введіть код',
  JOIN_CODE: 'Код заняття',
  QR_LABEL: 'QR-код для входу в гру',
  HEAD_COUNT: (n: number): string => `Підключилися: ${String(n)}`,
  STAGES: { 1: 'Етап 1 — Архітектор', 2: 'Етап 2 — Тренер', 3: 'Етап 3 — Навігатор', 4: 'Етап 4 — Слідопит', 5: 'Етап 5 — Мандрівник' },
  /** `Фінал · етапів: {n}`: the lesson is over, n stages were run. */
  FINAL: (levels: number): string => `Фінал · етапів: ${String(levels)}`,
  PAUSED: 'Пауза',
  PAGE: (k: number, n: number): string => `Сторінка ${String(k)} з ${String(n)}`,
  WINNERS: 'Переможці',
  PLACE: (n: number): string => `${String(n)} місце`,
  FINAL_PENDING: 'Підбиваємо підсумки…',
  CANCELLED: 'Вчитель скасував заняття',
} as const;
