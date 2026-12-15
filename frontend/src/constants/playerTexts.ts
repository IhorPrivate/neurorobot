import type { AvatarDto, ModelOrigin, ProblemCode } from '@/types';

/*
 * Russian texts of the player application (feature 13). Kind and without a punishing tone
 * (specification 14.2). Streams B and C keep their own texts in `architectTexts` and `trainerTexts`.
 */

/** What the pupil reads for each problem code of the contract; the code decides, never the server text. */
export const PROBLEM_TEXTS: Record<ProblemCode, string> = {
  VALIDATION_FAILED: 'Проверь введённые данные и попробуй ещё раз.',
  MALFORMED_REQUEST: 'Запрос не получился. Попробуй ещё раз.',
  UNAUTHENTICATED: 'Нужно войти в игру заново.',
  INVALID_CREDENTIALS: 'Данные для входа не подошли.',
  RECOVERY_FAILED: 'Код восстановления не подошёл. Проверь код занятия и код восстановления.',
  SCREEN_TOKEN_INVALID: 'Ссылка для экрана больше не действует.',
  FORBIDDEN: 'Это действие сейчас недоступно.',
  CSRF_INVALID: 'Страница устарела. Обнови её и попробуй ещё раз.',
  SESSION_NOT_FOUND: 'Занятие с таким кодом не найдено. Проверь код.',
  PARTICIPANT_NOT_FOUND: 'Мы не нашли твоего робота в этом занятии.',
  MODEL_NOT_FOUND: 'Такой версии нейросети нет.',
  ATTEMPT_NOT_FOUND: 'Такой попытки нет.',
  TRAINING_JOB_NOT_FOUND: 'Такого обучения нет.',
  WORLD_NOT_FOUND: 'Игровой мир не найден.',
  STATE_VERSION_CONFLICT: 'Данные обновились. Посмотри на новое состояние и повтори.',
  COMMAND_ID_REUSED: 'Данные обновились. Посмотри на новое состояние и повтори.',
  ILLEGAL_TRANSITION: 'Сейчас так сделать нельзя.',
  ACTIVE_SESSION_EXISTS: 'Занятие уже идёт.',
  ALIAS_TAKEN: 'Такой ник уже занят. Придумай другой.',
  SESSION_NOT_JOINABLE: 'К этому занятию сейчас нельзя присоединиться.',
  SESSION_NOT_IN_LOBBY: 'Занятие уже началось.',
  SESSION_NOT_ACTIVE: 'Занятие ещё не началось.',
  SESSION_PAUSED: 'Пауза: ждём преподавателя.',
  SESSION_FINISHED: 'Занятие завершено.',
  STAGE_NOT_OPEN: 'Этот уровень сейчас закрыт.',
  ATTEMPT_RUNNING: 'Робот ещё едет. Дождись конца зачёта.',
  TRAINING_ACTIVE: 'Робот ещё учится. Дождись конца обучения.',
  ATTEMPT_LIMIT_REACHED: 'Зачётные запуски на этом уровне закончились.',
  NO_MODEL: 'У робота пока нет нейросети.',
  INSUFFICIENT_BALANCE: 'Не хватает очков развития.',
  ARCHITECTURE_NOT_ALLOWED: 'Такую схему на этом уровне выбрать нельзя.',
  WEIGHT_NOT_EDITABLE: 'Веса на этом уровне менять нельзя.',
  WEIGHT_INDEX_OUT_OF_RANGE: 'Такой связи в сети нет.',
  MODEL_VERSION_LIMIT: 'Сохранено слишком много версий нейросети.',
  ROLLBACK_TARGET_INVALID: 'К этой версии вернуться нельзя.',
  OBSERVATION_SIZE_MISMATCH: 'Набор значений датчиков не подходит этой сети.',
  OBSERVATION_OUT_OF_RANGE: 'Значение датчика вне допустимого диапазона.',
  PACK_NOT_AVAILABLE: 'Этот пакет обучения сейчас недоступен.',
  PACK_LIMIT_REACHED: 'Этот пакет уже куплен максимальное число раз.',
  STRATEGY_NOT_ALLOWED: 'Такую стратегию на этом уровне выбрать нельзя.',
  UPGRADE_NOT_AVAILABLE: 'Это улучшение сейчас недоступно.',
  UPGRADE_ALREADY_OWNED: 'Это улучшение у тебя уже есть.',
  ALIAS_REJECTED: 'Такой ник не подходит. Придумай другой игровой ник.',
  SESSION_FULL: 'В занятии не осталось мест.',
  WORLD_NOT_ACTIVE: 'Этот игровой мир сейчас недоступен.',
  RATE_LIMITED: 'Слишком много попыток подряд. Подожди немного.',
  INTERNAL_ERROR: 'Что-то пошло не так у нас. Попробуй ещё раз чуть позже.',
};

/** Texts of the one command pattern (`usePlayerCommand`). */
export const COMMAND_TEXTS = {
  NETWORK: 'Нет связи. Действие не потеряно: нажми ещё раз, когда связь вернётся.',
  CONFLICT: 'Данные обновились. Мы показали новое состояние, повтори действие.',
  /** A refusal whose code has no text of its own. */
  FAILED: 'Не удалось выполнить действие. Попробуй ещё раз.',
  /** `Слишком много запросов. Подожди {seconds} с.` */
  RATE_LIMITED: (seconds: number): string => `Слишком много запросов. Подожди ${String(seconds)} с.`,
} as const;

/** Why every mutation control is locked right now. */
export const LOCK = {
  PAUSED: 'Пауза: преподаватель остановил игру.',
  OFFLINE: 'Нет интернета: действия включатся, когда связь вернётся.',
  RECONNECTING: 'Восстанавливаем связь: действия включатся через мгновение.',
  LOADING: 'Загружаем данные…',
} as const;

/** What a model version came from. */
export const MODEL_ORIGIN_TEXTS: Record<ModelOrigin, string> = {
  INITIAL: 'Начальная версия',
  ARCHITECTURE: 'Новая архитектура',
  MANUAL_WEIGHTS: 'Веса изменены вручную',
  TRAINED: 'После обучения',
  ROLLBACK: 'Возврат к прежней версии',
  UPGRADE: 'Новый датчик',
};

/** Names of the two levels. */
export const STAGE_TITLES = { 1: 'Архитектор', 2: 'Тренер' } as const;

/** Name of the game currency. */
export const CURRENCY = 'Очки развития';

/** Texts of the shell: join, recovery, lobby, play page, waiting and final views. */
export const SHELL_TEXTS = {
  LOADING: 'Загружаем игру…',
  LOAD_FAILED: 'Не удалось загрузить игру',
  LOAD_FAILED_HINT: 'Проверь интернет. Мы попробуем ещё раз сами.',
  RETRY: 'Повторить',
  JOIN: {
    HEADING: 'Вход в игру',
    CODE: 'Код занятия',
    ALIAS: 'Игровой ник',
    ROBOT_NAME: 'Имя робота',
    BODY_COLOR: 'Цвет корпуса',
    EYES: 'Глаза',
    DETAIL: 'Деталь',
    SUBMIT: 'Присоединиться',
    REAL_NAME_WARNING: 'Не пиши настоящее имя и фамилию — придумай игровой ник.',
    HAVE_RECOVERY_CODE: 'У меня есть код восстановления',
    CODE_HINT: 'Шесть символов с экрана или из QR-ссылки.',
    CHECKING_CODE: 'Ищем занятие…',
    /** `{title}: {count} из {max} игроков` */
    SESSION_LINE: (title: string, count: number, max: number): string =>
      `${title}: ${String(count)} из ${String(max)} игроков`,
    NOT_JOINABLE: 'К этому занятию сейчас нельзя присоединиться.',
    ALIAS_INVALID: 'Ник: от 2 до 20 символов, буквы, цифры, пробел, «_» или «-».',
    ROBOT_NAME_INVALID: 'Имя робота: от 2 до 20 символов, буквы, цифры, пробел, «_» или «-».',
    CODE_INVALID: 'Код занятия — шесть символов.',
    ROBOT_PREVIEW: 'Так будет выглядеть твой робот',
    /** A live cookie on the join page: `Ты уже в игре как {alias}.` */
    CONTINUE_LINE: (alias: string): string => `Ты уже в игре как ${alias}.`,
    CONTINUE: 'Продолжить игру',
  },
  RECOVERY: {
    HEADING: 'Твой код восстановления',
    HINT: 'Запиши его или сделай снимок экрана: с ним можно вернуться в игру, если страница закроется.',
    START: 'Начать',
  },
  RECOVER: {
    HEADING: 'Возвращение в игру',
    CODE: 'Код занятия',
    RECOVERY_CODE: 'Код восстановления',
    SUBMIT: 'Вернуться',
    RECOVERY_CODE_HINT: 'Формат XXXX-XXXX.',
    CODE_INVALID: 'Код занятия — шесть символов.',
    RECOVERY_CODE_INVALID: 'Код восстановления выглядит так: XXXX-XXXX.',
    BACK_TO_JOIN: 'Вернуться ко входу',
  },
  LOBBY: {
    READY: 'Я готов',
    NOT_READY: 'Я ещё не готов',
    WAITING: 'Ждём начала занятия',
    HELP: 'Когда преподаватель начнёт, откроется первый уровень. Пока можно проверить внешний вид робота.',
    ROBOT_LINE: (robotName: string): string => `Твой робот: ${robotName}`,
  },
  HEADER: {
    ATTEMPTS: (used: number, max: number): string => `${String(used)} из ${String(max)}`,
    ATTEMPTS_LABEL: 'Зачётные запуски',
    BALANCE_LABEL: CURRENCY,
    LEVEL: (title: string): string => `Уровень: ${title}`,
  },
  PAUSE: {
    TITLE: 'Пауза',
    DEFAULT_MESSAGE: 'Преподаватель остановил игру. Скоро продолжим.',
    READING_ALLOWED: 'Смотреть результаты и историю можно.',
  },
  TABS: { LABEL: 'Разделы игры' },
  HISTORY: { LINK: 'Вся история попыток' },
  STAGE_COMPLETE: {
    ASK: 'Я закончил уровень',
    CONFIRM: 'Да, закончить',
    CANCEL: 'Ещё поиграю',
    WARNING: 'Вернуться на уровень будет нельзя: дальше ждём преподавателя.',
    NEED_ATTEMPT: 'Сначала сделай хотя бы один зачётный запуск.',
  },
  WAITING: {
    HEADING: 'Уровень завершён',
    WAIT: 'Ждём преподавателя: следующий уровень откроет он.',
    BEST: 'Твой лучший результат',
    NO_BEST: 'Зачётных результатов пока нет.',
    NETWORK: 'Твоя нейросеть',
    HELP: 'Пока ждёшь, можно посмотреть свою сеть и историю попыток.',
    HISTORY_LINK: 'Открыть историю попыток',
  },
  FINAL: {
    HEADING: 'Итоги',
    CANCELLED: 'Занятие отменено',
    CANCELLED_HINT: 'Преподаватель завершил занятие раньше. Спасибо, что играл!',
    STAGE_SCORE: (title: string): string => `${title}: результат`,
    NO_SCORE: '—',
    OVERALL: 'Общий результат',
    PLACE_OVERALL: 'Место в общем рейтинге',
    PLACE_QUALITY: 'Место по качеству',
    PLACE_SPEED: 'Место по скорости',
    PLACE: (position: number | null, count: number): string =>
      position === null ? '—' : `${String(position)} из ${String(count)}`,
    LEARNED: 'Чему научился твой робот',
    LEARNED_UP: (first: number, last: number): string =>
      `В начале обучения успехов было ${String(first)} %, в конце — ${String(last)} %.`,
    LEARNED_FLAT: 'Обучение не всегда сразу даёт заметный результат — это нормально для нейросетей.',
    NEXT: 'Следующий шаг',
    HISTORY_LINK: 'Открыть историю попыток',
  },
  STATIC_CHECK: {
    HEADING: 'Проверка нейросети',
    HINT: 'Выбери значения датчиков и посмотри, что решит робот.',
    CHECK: 'Проверить',
    CHECKING: 'Считаем…',
    SENSOR_ON: 'включён',
    SENSOR_OFF: 'выключен',
    RESULT: 'Робот выберет',
    SCORES: 'Оценки действий',
    FAILED: 'Не получилось проверить. Попробуй ещё раз.',
  },
} as const;

/** Names of the avatar choices of the customizer. */
export const AVATAR_TEXTS = {
  bodyColor: {
    SKY: 'Небесный',
    TEAL: 'Бирюзовый',
    MINT: 'Мятный',
    VIOLET: 'Фиолетовый',
    AMBER: 'Янтарный',
    CORAL: 'Коралловый',
  },
  eyeStyle: { ROUND: 'Круглые', OVAL: 'Овальные', VISOR: 'Визор', PIXEL: 'Пиксели' },
  detail: { NONE: 'Без детали', ANTENNA: 'Антенна', STRIPES: 'Полосы', BOLTS: 'Болты' },
} as const satisfies { [K in keyof AvatarDto]: Record<AvatarDto[K], string> };
