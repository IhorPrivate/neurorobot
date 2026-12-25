import type { AvatarDto, ModelOrigin, ProblemCode } from '@/types';

/*
 * Ukrainian texts of the player application (feature 13). Kind and without a punishing tone
 * (specification 14.2). The Architect and Trainer levels keep their texts in `architectTexts` and `trainerTexts`.
 */

/** What the pupil reads for each problem code of the contract; the code decides, never the server text. */
export const PROBLEM_TEXTS: Record<ProblemCode, string> = {
  VALIDATION_FAILED: 'Перевір введені дані й спробуй ще раз.',
  MALFORMED_REQUEST: 'Запит не вдався. Спробуй ще раз.',
  UNAUTHENTICATED: 'Потрібно знову увійти в гру.',
  INVALID_CREDENTIALS: 'Дані для входу не підійшли.',
  RECOVERY_FAILED: 'Код відновлення не підійшов. Перевір код заняття й код відновлення.',
  SCREEN_TOKEN_INVALID: 'Посилання для проєктора більше не діє.',
  FORBIDDEN: 'Ця дія зараз недоступна.',
  CSRF_INVALID: 'Сторінка застаріла. Онови її й спробуй ще раз.',
  SESSION_NOT_FOUND: 'Заняття з таким кодом не знайдено. Перевір код.',
  PARTICIPANT_NOT_FOUND: 'Ми не знайшли твого робота на цьому занятті.',
  MODEL_NOT_FOUND: 'Такої версії нейромережі немає.',
  ATTEMPT_NOT_FOUND: 'Такої спроби немає.',
  TRAINING_JOB_NOT_FOUND: 'Такого навчання немає.',
  WORLD_NOT_FOUND: 'Ігровий світ не знайдено.',
  STATE_VERSION_CONFLICT: 'Дані оновилися. Подивись на новий стан і повтори.',
  COMMAND_ID_REUSED: 'Дані оновилися. Подивись на новий стан і повтори.',
  ILLEGAL_TRANSITION: 'Зараз так зробити не можна.',
  ACTIVE_SESSION_EXISTS: 'Заняття вже триває.',
  ALIAS_TAKEN: 'Такий нік уже зайнятий. Вигадай інший.',
  SESSION_NOT_JOINABLE: 'До цього заняття зараз не можна приєднатися.',
  SESSION_NOT_IN_LOBBY: 'Заняття вже почалося.',
  SESSION_NOT_ACTIVE: 'Заняття ще не почалося.',
  SESSION_PAUSED: 'Пауза: чекаємо на вчителя.',
  SESSION_FINISHED: 'Заняття завершено.',
  STAGE_NOT_OPEN: 'Цей рівень зараз закритий.',
  ATTEMPT_RUNNING: 'Робот ще їде. Дочекайся кінця залікового запуску.',
  TRAINING_ACTIVE: 'Робот ще навчається. Дочекайся кінця навчання.',
  ATTEMPT_LIMIT_REACHED: 'Залікові запуски на цьому рівні закінчилися.',
  NO_MODEL: 'У робота поки що немає нейромережі.',
  INSUFFICIENT_BALANCE: 'Не вистачає очок розвитку.',
  ARCHITECTURE_NOT_ALLOWED: 'Таку архітектуру на цьому рівні обрати не можна.',
  WEIGHT_NOT_EDITABLE: 'Ваги на цьому рівні змінювати не можна.',
  WEIGHT_INDEX_OUT_OF_RANGE: 'Такого зв’язку в мережі немає.',
  MODEL_VERSION_LIMIT: 'Збережено забагато версій нейромережі.',
  ROLLBACK_TARGET_INVALID: 'До цієї версії повернутися не можна.',
  OBSERVATION_SIZE_MISMATCH: 'Набір значень датчиків не підходить цій мережі.',
  OBSERVATION_OUT_OF_RANGE: 'Значення датчика поза допустимим діапазоном.',
  PACK_NOT_AVAILABLE: 'Цей пакет навчання зараз недоступний.',
  PACK_LIMIT_REACHED: 'Цей пакет уже куплено максимальну кількість разів.',
  STRATEGY_NOT_ALLOWED: 'Таку стратегію на цьому рівні обрати не можна.',
  UPGRADE_NOT_AVAILABLE: 'Це покращення зараз недоступне.',
  UPGRADE_ALREADY_OWNED: 'Це покращення в тебе вже є.',
  ALIAS_REJECTED: 'Такий нік не підходить. Вигадай інший ігровий нік.',
  SESSION_FULL: 'На занятті не залишилося місць.',
  WORLD_NOT_ACTIVE: 'Цей ігровий світ зараз недоступний.',
  RATE_LIMITED: 'Забагато спроб поспіль. Зачекай трохи.',
  INTERNAL_ERROR: 'Щось пішло не так з нашого боку. Спробуй ще раз трохи пізніше.',
};

/** Texts of the one command pattern (`usePlayerCommand`). */
export const COMMAND_TEXTS = {
  NETWORK: 'Немає зв’язку. Дію не втрачено: натисни ще раз, коли зв’язок повернеться.',
  CONFLICT: 'Дані оновилися. Ми показали новий стан, повтори дію.',
  /** A refusal whose code has no text of its own. */
  FAILED: 'Не вдалося виконати дію. Спробуй ще раз.',
  /** `Забагато запитів. Зачекай {seconds} с.` */
  RATE_LIMITED: (seconds: number): string => `Забагато запитів. Зачекай ${String(seconds)} с.`,
} as const;

/** Why every mutation control is locked right now. */
export const LOCK = {
  PAUSED: 'Пауза: вчитель зупинив гру.',
  OFFLINE: 'Немає інтернету: дії ввімкнуться, коли зв’язок повернеться.',
  RECONNECTING: 'Відновлюємо зв’язок: дії ввімкнуться за мить.',
  LOADING: 'Завантажуємо дані…',
} as const;

/** What a model version came from. */
export const MODEL_ORIGIN_TEXTS: Record<ModelOrigin, string> = {
  INITIAL: 'Початкова версія',
  ARCHITECTURE: 'Нова архітектура',
  MANUAL_WEIGHTS: 'Ваги змінено вручну',
  TRAINED: 'Після навчання',
  ROLLBACK: 'Повернення до попередньої версії',
  UPGRADE: 'Новий датчик',
};

/** Names of the levels. */
export const STAGE_TITLES = { 1: 'Архітектор', 2: 'Тренер', 3: 'Навігатор', 4: 'Слідопит', 5: 'Мандрівник' } as const;

/** Name of the game currency. */
export const CURRENCY = 'Очки розвитку';

/** Texts of the shell: join, recovery, lobby, play page, waiting and final views. */
export const SHELL_TEXTS = {
  GUIDE_LINK: 'Як грати',
  LOADING: 'Завантажуємо гру…',
  LOAD_FAILED: 'Не вдалося завантажити гру',
  LOAD_FAILED_HINT: 'Перевір інтернет. Ми спробуємо ще раз самі.',
  RETRY: 'Повторити',
  JOIN: {
    HEADING: 'Вхід у гру',
    CODE: 'Код заняття',
    ALIAS: 'Ігровий нік',
    ROBOT_NAME: 'Ім’я робота',
    BODY_COLOR: 'Колір корпусу',
    EYES: 'Очі',
    DETAIL: 'Деталь',
    SUBMIT: 'Приєднатися',
    REAL_NAME_WARNING: 'Не пиши справжні ім’я та прізвище — вигадай ігровий нік.',
    HAVE_RECOVERY_CODE: 'У мене є код відновлення',
    CODE_HINT: 'Шість символів з екрана або з QR-посилання.',
    CHECKING_CODE: 'Шукаємо заняття…',
    /** `{title}: гравців {count} з {max}` */
    SESSION_LINE: (title: string, count: number, max: number): string =>
      `${title}: гравців ${String(count)} з ${String(max)}`,
    NOT_JOINABLE: 'До цього заняття зараз не можна приєднатися.',
    ALIAS_INVALID: 'Нік: від 2 до 20 символів, літери, цифри, пробіл, «_» або «-».',
    ROBOT_NAME_INVALID: 'Ім’я робота: від 2 до 20 символів, літери, цифри, пробіл, «_» або «-».',
    CODE_INVALID: 'Код заняття — шість символів.',
    ROBOT_PREVIEW: 'Так виглядатиме твій робот',
    /** A live cookie on the join page: `Ти вже в грі як {alias}.` */
    CONTINUE_LINE: (alias: string): string => `Ти вже в грі як ${alias}.`,
    CONTINUE: 'Продовжити гру',
  },
  RECOVERY: {
    HEADING: 'Твій код відновлення',
    HINT: 'Запиши його або зроби знімок екрана: з ним можна повернутися в гру, якщо сторінка закриється.',
    START: 'Почати',
  },
  RECOVER: {
    HEADING: 'Повернення в гру',
    CODE: 'Код заняття',
    RECOVERY_CODE: 'Код відновлення',
    SUBMIT: 'Повернутися',
    RECOVERY_CODE_HINT: 'Формат XXXX-XXXX.',
    CODE_INVALID: 'Код заняття — шість символів.',
    RECOVERY_CODE_INVALID: 'Код відновлення має такий вигляд: XXXX-XXXX.',
    BACK_TO_JOIN: 'Повернутися до входу',
  },
  LOBBY: {
    READY: 'Готово',
    NOT_READY: 'Я ще готуюся',
    WAITING: 'Чекаємо на початок заняття',
    HELP: 'Коли вчитель почне, відкриється перший рівень. Поки що можна перевірити вигляд робота.',
    ROBOT_LINE: (robotName: string): string => `Твій робот: ${robotName}`,
  },
  HEADER: {
    ATTEMPTS: (used: number, max: number): string => `${String(used)} з ${String(max)}`,
    ATTEMPTS_LABEL: 'Залікові запуски',
    BALANCE_LABEL: CURRENCY,
    LEVEL: (title: string): string => `Рівень: ${title}`,
  },
  PAUSE: {
    TITLE: 'Пауза',
    DEFAULT_MESSAGE: 'Вчитель зупинив гру. Скоро продовжимо.',
    READING_ALLOWED: 'Дивитися результати й історію можна.',
  },
  TABS: { LABEL: 'Розділи гри' },
  HISTORY: { LINK: 'Уся історія спроб' },
  /** One idea of each new level, shown above the map. */
  LEVEL_HINTS: {
    3: 'Це нова карта: мозок, навчений на старій, тут помилятиметься. Навчи його знову; датчик може допомогти.',
    4: 'Датчики фінішу працюють лише в підсвіченій зоні біля фінішу, далі показують 0. Навчи робота діяти й без них.',
    5: 'Робот навчається на двох навчальних картах, заліковий запуск — на третій. Один маршрут напам’ять не допоможе.',
  },
  STAGE_COMPLETE: {
    ASK: 'Завершити рівень',
    CONFIRM: 'Так, завершити',
    CANCEL: 'Ще пограю',
    WARNING: 'Повернутися на рівень уже не можна буде: далі чекаємо на вчителя.',
    NEED_ATTEMPT: 'Спочатку зроби хоча б один заліковий запуск.',
  },
  WAITING: {
    HEADING: 'Рівень завершено',
    WAIT: 'Чекаємо: наступний рівень відкриє вчитель.',
    BEST: 'Твій найкращий результат',
    NO_BEST: 'Залікових результатів поки що немає.',
    NETWORK: 'Твоя нейромережа',
    HELP: 'Поки чекаєш, можна переглянути свою мережу та історію спроб.',
    HISTORY_LINK: 'Відкрити історію спроб',
  },
  FINAL: {
    HEADING: 'Підсумки',
    CANCELLED: 'Заняття скасовано',
    CANCELLED_HINT: 'Вчитель завершив заняття раніше. Дякуємо за гру!',
    STAGE_SCORE: (title: string): string => `${title}: результат`,
    NO_SCORE: '—',
    OVERALL: 'Загальний результат',
    PLACE_OVERALL: 'Місце в загальному рейтингу',
    PLACE_QUALITY: 'Місце за якістю',
    PLACE_SPEED: 'Місце за швидкістю',
    PLACE: (position: number | null, count: number): string =>
      position === null ? '—' : `${String(position)} з ${String(count)}`,
    PERCENT_LABEL: 'Успіхи на тренуванні',
    /** `Робот дійшов до фінішу в 37 % тренувальних епізодів`; null: no training run yet. */
    PERCENT: (percent: number | null): string =>
      percent === null
        ? 'Цього разу без фінішу. Нейромережі вчаться поступово — це нормально.'
        : `Робот дійшов до фінішу в ${String(percent)} % тренувальних епізодів`,
    LEARNED: 'Чого навчився твій робот',
    LEARNED_UP: (first: number, last: number): string =>
      `На початку навчання успіхів було ${String(first)} %, наприкінці — ${String(last)} %.`,
    LEARNED_FLAT: 'Навчання не завжди одразу дає помітний результат — це нормально для нейромереж.',
    NEXT: 'Наступний крок',
    HISTORY_LINK: 'Відкрити історію спроб',
  },
  STATIC_CHECK: {
    HEADING: 'Перевірка нейромережі',
    HINT: 'Обери значення датчиків і подивись, що вирішить робот.',
    CHECK: 'Перевірити',
    CHECKING: 'Рахуємо…',
    SENSOR_ON: 'увімкнено',
    SENSOR_OFF: 'вимкнено',
    RESULT: 'Робот обере',
    SCORES: 'Оцінки дій',
    FAILED: 'Не вдалося перевірити. Спробуй ще раз.',
  },
} as const;

/** Names of the avatar choices of the customizer. */
export const AVATAR_TEXTS = {
  bodyColor: {
    SKY: 'Небесний',
    TEAL: 'Бірюзовий',
    MINT: 'М’ятний',
    VIOLET: 'Фіолетовий',
    AMBER: 'Бурштиновий',
    CORAL: 'Кораловий',
  },
  eyeStyle: { ROUND: 'Круглі', OVAL: 'Овальні', VISOR: 'Візор', PIXEL: 'Пікселі' },
  detail: { NONE: 'Без деталі', ANTENNA: 'Антена', STRIPES: 'Смуги', BOLTS: 'Болти' },
} as const satisfies { [K in keyof AvatarDto]: Record<AvatarDto[K], string> };
