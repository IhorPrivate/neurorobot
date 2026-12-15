/** Russian texts of the projector page (`/screen/:sessionId`). */
export const SCREEN_TEXTS = {
  TITLE: 'NeuroRobot',
  CONNECTING: 'Подключаем экран…',
  NOT_CONNECTED: 'Экран не подключён или ссылка устарела. Откройте актуальную ссылку проектора в панели учителя.',
  TOKEN_INVALID:
    'Ссылка проектора недействительна: учитель мог выдать новую. Откройте актуальную ссылку в панели учителя.',
  NOT_FOUND: 'Занятие не найдено или уже удалено.',
  WAITING: 'Ждём начала занятия',
  JOIN_HINT: 'Отсканируйте QR-код или откройте ссылку и введите код',
  JOIN_CODE: 'Код занятия',
  QR_LABEL: 'QR-код для входа в игру',
  HEAD_COUNT: (n: number): string => `Подключились: ${String(n)}`,
  STAGES: { 1: 'Этап 1 — Архитектор', 2: 'Этап 2 — Тренер', 3: 'Финал' },
  PAUSED: 'Пауза',
  PAGE: (k: number, n: number): string => `Страница ${String(k)} из ${String(n)}`,
  WINNERS: 'Победители',
  PLACE: (n: number): string => `${String(n)} место`,
  FINAL_PENDING: 'Подводим итоги…',
  CANCELLED: 'Занятие отменено учителем',
} as const;

/** Rows of the overall table on one projector page. */
export const SCREEN_PAGE_SIZE = 10;
/** Rows of the overall table on one page of the final view (the podium sits above it in the same column). */
export const SCREEN_FINAL_PAGE_SIZE = 5;
/** Rows of each nomination table. */
export const SCREEN_NOMINATION_LIMIT = 5;
/** How long one page of the overall table stays on the screen. */
export const SCREEN_PAGE_INTERVAL_MS = 10_000;
/** Refresh period while the socket is not online, never synced, or in the lobby. */
export const SCREEN_POLL_MS = 30_000;

/** Failed socket opens in a row, with REST still answering, after which the socket counts as refused. */
export const SCREEN_SOCKET_REFUSED_AFTER = 3;
/** Refresh period of a healthy live connection (an event lost between subscribe and fetch). */
export const SCREEN_SAFETY_REFRESH_MS = 300_000;
/** Most winners on the final podium. */
export const SCREEN_WINNERS_MAX = 6;
/** Delays before the 1st, 2nd, 3rd and later retries of the token exchange. */
export const SCREEN_ACCESS_RETRY_MS = [2_000, 5_000, 10_000, 30_000] as const;
