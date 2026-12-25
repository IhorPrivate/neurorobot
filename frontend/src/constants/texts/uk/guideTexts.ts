/** Ukrainian texts of the guide deck and its widgets (feature 21). */
export const GUIDE_TEXTS = {
  DECK: { PREV: 'Назад', NEXT: 'Далі', PROGRESS: 'Перебіг презентації', POSITION: (k: number, n: number): string => `Слайд ${String(k)} з ${String(n)}` },
  ART: {
    robot: 'Робот, який їде клітинками карти.',
    join: 'Телефон з QR-кодом і кодом заняття.',
    loop: 'Цикл гри по колу: налаштуй, тренуй, запусти, подивись.',
    layers: 'Датчики, прихований шар і дії нейромережі.',
    architectures: 'Три нейромережі: без прихованого шару, з 2 і з 3 нейронами.',
    map: 'Карта: старт, фініш, стіна, небезпечна зона і бонус.',
    strategies: 'Три стратегії: дослідник, обережний, шукач винагород.',
    podium: 'Три таблиці рейтингу: загальний, якість і швидкість.',
    attempts: 'Три залікові запуски, найкращий позначено.',
  },
  ART_WORDS: { LOOP: ['Налаштуй', 'Тренуй', 'Запусти', 'Подивись'], LAYERS: ['Датчики', 'Прихований шар', 'Дії'], ATTEMPT: (n: number): string => `Залік ${String(n)}` },
  SENSORS: {
    TITLE: 'Датчики й рішення робота',
    SENSOR: { wall_ahead: 'Стіна попереду', goal_left: 'Фініш ліворуч', goal_right: 'Фініш праворуч' },
    ACTION: { forward: 'Вперед', left: 'Ліворуч', right: 'Праворуч' },
    CHOSEN: (action: string): string => `Робот обере: ${action}`,
    SCORE: 'оцінка',
    WEIGHT: 'вага',
    WEIGHT_OF: (sensor: string, on: boolean): string => `${sensor} (${on ? 'увімкнено' : 'вимкнено'}):`,
  },
  TRAINING: {
    TITLE: 'Навчання нейромережі',
    TRAIN: 'Почати навчання',
    RESET: 'Спочатку',
    EPISODES: (n: number): string => `Епізодів: ${String(n)}`,
    SUCCESS: (percent: number): string => `Успіхів: ${String(percent)} %`,
    NOTE: 'Результат не гарантовано',
    CHART: 'Частка успіхів під час навчання',
  },
  SCORE: {
    TITLE: 'Як рахуються бали',
    COLLISIONS: 'Зіткнення',
    STEPS: 'Кроки',
    STEPPER: {
      collisions: { less: 'Менше зіткнень', more: 'Більше зіткнень' },
      steps: { less: 'Менше кроків', more: 'Більше кроків' },
    },
    FORMULA: 'Бали = половина якості + половина швидкості',
  },
} as const;
