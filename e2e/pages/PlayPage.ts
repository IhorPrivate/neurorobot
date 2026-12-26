import type { Locator, Page } from '@playwright/test';

import { withLang, type Lang } from '../support/language';

/** The names of the tabs and levels, by their Ukrainian name, and the header texts, in English (`uiTexts`, `playerTexts` of the dictionaries). */
const EN = {
  tabs: { Карта: 'Map', Мозок: 'Brain', Історія: 'History' },
  levels: { Архітектор: 'Architect', Тренер: 'Trainer', Навігатор: 'Navigator', Слідопит: 'Pathfinder', Мандрівник: 'Traveller' },
  level: 'Level: ',
  attempts: 'Scored runs',
  balance: 'Development points',
  start: /^Start scored run/,
  paused: 'Paused',
  train: 'Start training',
  attemptPanel: 'Scored run',
} as const;

/**
 * The pupil's play page `/player/play`: lobby, the five levels, waiting and final views. Locators and
 * intents only; texts are copied from frontend/src/constants (playerTexts, architectTexts, trainerTexts, networkTexts).
 */
export class PlayPage {
  /**
   * @param page - the page
   * @param lang - the interface language of the page (Ukrainian by default); the members that speak English are the tabs, the level line,
   *   the header labels, the pause overlay, the attempt panel with its start button and result card, and the training start;
   *   every other member throws on an English page
   */
  constructor(
    private readonly page: Page,
    private readonly lang: Lang = 'uk',
  ) {}

  /** Opens the page by a full page load (English adds `?lang=en`; Ukrainian is the default and keeps the plain path). */
  async open(): Promise<void> {
    await this.page.goto(this.lang === 'en' ? withLang('/player/play', 'en') : '/player/play');
  }

  /** Throws on an English page: this member's texts are Ukrainian only, so a case that needs it in English must add the English text first. */
  private ukOnly(member: string): void {
    if (this.lang !== 'uk') throw new Error(`PlayPage.${member} is not available in English: its texts are Ukrainian only`);
  }

  // ---- header -------------------------------------------------------------------------------

  /** The robot name (level-1 heading of the header). */
  robot(): Locator {
    return this.page.getByRole('heading', { level: 1 });
  }

  /** The pupil's alias in the header. */
  alias(alias: string): Locator {
    return this.page.getByText(alias, { exact: true });
  }

  /** The level line, for example «Рівень: Архітектор». */
  level(title: keyof typeof EN.levels): Locator {
    return this.lang === 'en' ? this.page.getByText(`${EN.level}${EN.levels[title]}`) : this.page.getByText(`Рівень: ${title}`);
  }

  private stat(label: string): Locator {
    return this.page.locator('div:has(> dt)').filter({ hasText: label }).getByRole('definition');
  }

  /** The value of «Залікові запуски», for example «1 з 3». */
  attempts(): Locator {
    return this.stat(this.lang === 'en' ? EN.attempts : 'Залікові запуски');
  }

  /** The value of «Очки розвитку» (the balance). */
  balance(): Locator {
    return this.stat(this.lang === 'en' ? EN.balance : 'Очки розвитку');
  }

  // ---- shell: tabs, pause, connection, locks --------------------------------------------------

  /** One tab of «Розділи гри»: «Карта», «Мозок» or «Історія». */
  tab(name: 'Карта' | 'Мозок' | 'Історія'): Locator {
    return this.page.getByRole('tab', { name: this.lang === 'en' ? EN.tabs[name] : name });
  }

  /** Opens a tab. */
  async openTab(name: 'Карта' | 'Мозок' | 'Історія'): Promise<void> {
    await this.tab(name).click();
  }

  /** The pause overlay: the live region that shows «Пауза» and the teacher's message. */
  pauseOverlay(): Locator {
    return this.page.getByRole('status').filter({ hasText: this.lang === 'en' ? EN.paused : 'Пауза' });
  }

  /** The lock reason shown under a disabled button because of the pause. */
  pauseLock(): Locator {
    this.ukOnly('pauseLock');
    return this.page.getByText('Пауза: вчитель зупинив гру.').first();
  }

  /** The offline lock reason «Немає інтернету: дії ввімкнуться, коли зв’язок повернеться.». */
  offlineLock(): Locator {
    this.ukOnly('offlineLock');
    return this.page.getByText('Немає інтернету: дії ввімкнуться, коли зв’язок повернеться.').first();
  }

  /** The alert under an action after a lost answer or a refusal (`role=alert`). */
  message(): Locator {
    this.ukOnly('message');
    return this.page.getByRole('alert');
  }

  // ---- lobby --------------------------------------------------------------------------------

  /** The heading «Чекаємо на початок заняття» of the lobby. */
  lobbyHeading(): Locator {
    this.ukOnly('lobbyHeading');
    return this.page.getByRole('heading', { name: 'Чекаємо на початок заняття' });
  }

  /** The line «Твій робот: {robotName}». */
  robotLine(robotName: string): Locator {
    this.ukOnly('robotLine');
    return this.page.getByText(`Твій робот: ${robotName}`);
  }

  /** The button «Готово» (or «Я ще готуюся» once ready). */
  readyButton(): Locator {
    this.ukOnly('readyButton');
    return this.page.getByRole('button', { name: /^(Готово|Я ще готуюся)$/ });
  }

  // ---- attempt panel (tab «Карта») -------------------------------------------------------------

  /** The attempt panel «Заліковий запуск». */
  attemptPanel(): Locator {
    return this.page.getByRole('region', { name: this.lang === 'en' ? EN.attemptPanel : 'Заліковий запуск' });
  }

  /** The start button «Запустити залік» (with «(залишилося N)» once a run was used). */
  startAttempt(): Locator {
    return this.page.getByRole('button', { name: this.lang === 'en' ? EN.start : /^Запустити залік/ });
  }

  /** The text «Робот їде сам» while a run goes. */
  running(): Locator {
    this.ukOnly('running');
    return this.page.getByText('Робот їде сам').first();
  }

  /** The step line «Крок k» of a run; once a step exists the paragraph reads «Крок k · дія», so only the beginning is matched. */
  step(): Locator {
    this.ukOnly('step');
    return this.page.getByText(/^Крок \d+/);
  }

  /** The result card of the last run; its accessible name is the headline. */
  resultCard(): Locator {
    return this.attemptPanel().locator('section[data-outcome]');
  }

  /** The score line of the result card by label: «Якість», «Швидкість» or «Бали». */
  score(label: 'Якість' | 'Швидкість' | 'Бали'): Locator {
    this.ukOnly('score');
    return this.resultCard().getByText(label, { exact: true }).locator('..');
  }

  /** The text «Новий рекорд!». */
  newBest(): Locator {
    this.ukOnly('newBest');
    return this.page.getByText('Новий рекорд!');
  }

  /** The map of the level, a group named «Карта рівня «…»». */
  map(): Locator {
    this.ukOnly('map');
    return this.page.getByRole('group', { name: /^Карта рівня/ });
  }

  /** The rules section «Нарахування балів». */
  rules(): Locator {
    this.ukOnly('rules');
    return this.page.getByText('Нарахування балів');
  }

  // ---- levels 3 to 5 and the final view -------------------------------------------------------

  /** The one idea of the level above the map (levels 3 to 5). */
  levelHint(): Locator {
    return this.page.getByTestId('level-hint');
  }

  /** The switcher between the maps of level 5. */
  mapSwitcher(): Locator {
    return this.page.getByTestId('map-switcher');
  }

  /** One button of the switcher («Залікова», «Навчальна 1», «Навчальна 2»); the shown map's button has `aria-pressed="true"`. */
  mapChoice(label: string): Locator {
    return this.mapSwitcher().getByRole('button', { name: label, exact: true });
  }

  /** The note of a practice map. */
  mapNote(): Locator {
    return this.page.getByTestId('map-note');
  }

  /** The zone of the goal sensors drawn on a map (level 4). */
  goalZone(): Locator {
    return this.page.locator('[data-zone="goal-sensors"]');
  }

  /** The headings «{level}: результат» of the final view, one per level run. */
  finalStages(): Locator {
    this.ukOnly('finalStages');
    return this.page.getByRole('heading', { level: 3, name: /: результат$/ });
  }

  /** The badge «Загальний результат» with its value. */
  finalOverall(): Locator {
    this.ukOnly('finalOverall');
    return this.page.getByText('Загальний результат', { exact: true }).locator('..');
  }

  // ---- architecture (level 1, tab «Мозок») -----------------------------------------------------

  /** The radio of one architecture choice; the label is matched as a substring. */
  architectureChoice(label: string | RegExp): Locator {
    this.ukOnly('architectureChoice');
    return this.page.getByRole('group', { name: 'Обери архітектуру' }).getByRole('radio', { name: label });
  }

  /** All the choices of «Обери архітектуру». */
  architectureChoices(): Locator {
    this.ukOnly('architectureChoices');
    return this.page.getByRole('group', { name: 'Обери архітектуру' }).getByRole('radio');
  }

  /** The button «Зібрати мережу». */
  applyArchitecture(): Locator {
    this.ukOnly('applyArchitecture');
    return this.page.getByRole('button', { name: 'Зібрати мережу' });
  }

  /** The graph of the network, an `svg` named «Схема мережі робота» or «Схема нейромережі робота». */
  graph(): Locator {
    this.ukOnly('graph');
    return this.page.getByRole('img', { name: /Схема (мережі|нейромережі) робота/ });
  }

  /** The selectable connections of the graph (buttons «A → B, вага …»). */
  graphEdges(): Locator {
    this.ukOnly('graphEdges');
    return this.page.getByRole('button', { name: /→.*вага/ });
  }

  /** A connection of the graph by the titles of its ends. */
  edge(from: string, to: string): Locator {
    this.ukOnly('edge');
    return this.page.getByRole('button', { name: new RegExp(`^${from} → ${to},`) });
  }

  // ---- training panel -------------------------------------------------------------------------

  /** The radio of a training pack by a part of its title. */
  pack(title: string | RegExp): Locator {
    this.ukOnly('pack');
    return this.page.getByRole('group', { name: 'Пакет навчання' }).getByRole('radio', { name: title });
  }

  /** The radio of a strategy: «Дослідник», «Обережний» or «Шукач винагород». */
  strategy(title: string | RegExp): Locator {
    this.ukOnly('strategy');
    return this.page.getByRole('group', { name: 'Стратегія навчання' }).getByRole('radio', { name: title });
  }

  /** All the strategy radios. */
  strategies(): Locator {
    this.ukOnly('strategies');
    return this.page.getByRole('group', { name: 'Стратегія навчання' }).getByRole('radio');
  }

  /** The button «Почати навчання». */
  startTraining(): Locator {
    return this.page.getByRole('button', { name: this.lang === 'en' ? EN.train : 'Почати навчання' });
  }

  /** The training status line («Триває навчання», «Навчання завершено», ...). */
  trainingStatus(text: string | RegExp): Locator {
    return this.page.getByText(text);
  }

  /** The chart «Винагорода й успіхи під час навчання». */
  trainingChart(): Locator {
    this.ukOnly('trainingChart');
    return this.page.getByRole('img', { name: 'Винагорода й успіхи під час навчання' });
  }

  /** The heading «Підсумок навчання» of the summary. */
  trainingSummary(): Locator {
    this.ukOnly('trainingSummary');
    return this.page.getByRole('heading', { name: 'Підсумок навчання' });
  }

  /** The section «Що змінилося у вагах» (before and after of the trained weights). */
  weightChanges(): Locator {
    this.ukOnly('weightChanges');
    return this.page.getByText('Що змінилося у вагах');
  }

  // ---- shop, wallet, versions -----------------------------------------------------------------

  /** The shop card (list item) of a sensor by its title, for example «Небезпека попереду». */
  shopCard(title: string | RegExp): Locator {
    this.ukOnly('shopCard');
    return this.page.getByRole('region', { name: 'Магазин датчиків' }).getByRole('listitem').filter({ hasText: title });
  }

  /** The button «Купити» of a shop card. */
  buy(title: string | RegExp): Locator {
    this.ukOnly('buy');
    return this.shopCard(title).getByRole('button', { name: 'Купити' });
  }

  /** The mark «Куплено» of a shop card. */
  bought(title: string | RegExp): Locator {
    this.ukOnly('bought');
    return this.shopCard(title).getByText('Куплено');
  }

  /** The wallet history rows (section «Історія очок»). */
  walletRows(): Locator {
    this.ukOnly('walletRows');
    return this.page.getByRole('region', { name: 'Історія очок' }).getByRole('listitem');
  }

  /** A version row of «Версії моделі» by a part of its text. */
  version(text: string | RegExp): Locator {
    this.ukOnly('version');
    return this.page.getByRole('region', { name: 'Версії моделі' }).getByRole('listitem').filter({ hasText: text });
  }

  /** The button «Порівняти» of a version row. */
  compare(text: string | RegExp): Locator {
    this.ukOnly('compare');
    return this.version(text).getByRole('button', { name: 'Порівняти' });
  }

  /** The button «Повернути цю версію» of a version row. */
  rollback(text: string | RegExp): Locator {
    this.ukOnly('rollback');
    return this.version(text).getByRole('button', { name: 'Повернути цю версію' });
  }

  /** The comparison text of the open version row (diff summary or the not-comparable text). */
  compareSummary(text: string | RegExp): Locator {
    this.ukOnly('compareSummary');
    return this.page.getByText(text);
  }

  // ---- weight lab (level 2) -------------------------------------------------------------------

  /** The weight lab «Ручне налаштування ваг». */
  weightLab(): Locator {
    this.ukOnly('weightLab');
    return this.page.getByRole('region', { name: 'Ручне налаштування ваг' });
  }

  /** The editor sheet «Зміна параметра» (a modal dialog) with the slider, «Зберегти» and «Скасувати». */
  editor(): Locator {
    this.ukOnly('editor');
    return this.page.getByRole('dialog', { name: 'Зміна параметра' });
  }

  /** The slider of the weight editor. */
  weightSlider(): Locator {
    this.ukOnly('weightSlider');
    return this.editor().getByRole('slider');
  }

  /** The output that shows the value being edited, for example «+0,90 (додатне значення)». */
  weightValue(): Locator {
    this.ukOnly('weightValue');
    return this.editor().locator('output');
  }

  /** The button «Зберегти» of the editor. */
  saveWeight(): Locator {
    this.ukOnly('saveWeight');
    return this.editor().getByRole('button', { name: 'Зберегти', exact: true });
  }

  /** The button «Скасувати» of the editor. */
  discardWeight(): Locator {
    this.ukOnly('discardWeight');
    return this.editor().getByRole('button', { name: 'Скасувати', exact: true });
  }

  /** The line «Незбережених змін: n» or «Незбережених змін немає». */
  draft(): Locator {
    this.ukOnly('draft');
    return this.page.getByText(/Незбережених змін/);
  }

  /**
   * Selects a connection of the lab graph with the keyboard (focus and Enter, as the hit line of an edge offers it:
   * a pointer click may land on a neighbouring hit line where edges cross), which opens the editor sheet.
   */
  async selectEdge(from: string, to: string): Promise<void> {
    this.ukOnly('selectEdge');
    await this.edge(from, to).focus();
    await this.page.keyboard.press('Enter');
  }

  /**
   * Selects a connection, moves the slider to `value` with the keyboard and presses «Зберегти».
   * The slider is a controlled React input: `fill` would set the value behind React's back, so Home and
   * the arrow keys move it (each press is one `step`, from the minimum -1).
   */
  async setWeight(from: string, to: string, value: number, step = 0.05): Promise<void> {
    this.ukOnly('setWeight');
    await this.selectEdge(from, to);
    const slider = this.weightSlider();
    await slider.focus();
    await slider.press('Home');
    const presses = Math.round((value + 1) / step);
    for (let press = 0; press < presses; press += 1) await slider.press('ArrowRight');
    await this.saveWeight().click();
  }

  // ---- static check (show math) ---------------------------------------------------------------

  /** The static-check section «Перевірка нейромережі». */
  staticCheck(): Locator {
    this.ukOnly('staticCheck');
    return this.page.getByRole('region', { name: 'Перевірка нейромережі' });
  }

  /** A sensor toggle by the title of the observation (pressed state in `aria-pressed`). */
  sensor(title: string | RegExp): Locator {
    this.ukOnly('sensor');
    return this.staticCheck().getByRole('button', { name: title }).first();
  }

  /** One value of a signed sensor group («−1», «0», «+1»). */
  sensorChoice(group: string | RegExp, label: string): Locator {
    this.ukOnly('sensorChoice');
    return this.staticCheck().getByRole('group', { name: group }).getByRole('button', { name: label, exact: true });
  }

  /** The button «Перевірити». */
  check(): Locator {
    this.ukOnly('check');
    return this.staticCheck().getByRole('button', { name: 'Перевірити' });
  }

  /** The result line «Робот обере: {action}». */
  checkResult(): Locator {
    this.ukOnly('checkResult');
    return this.staticCheck().getByText(/^Робот обере/);
  }

  /** The score lines under «Оцінки дій». */
  checkScores(): Locator {
    this.ukOnly('checkScores');
    return this.staticCheck().getByRole('listitem').filter({ hasText: /\d[.,]\d/ });
  }

  // ---- stage complete, waiting, final ---------------------------------------------------------

  /** The button «Завершити рівень». */
  completeStage(): Locator {
    this.ukOnly('completeStage');
    return this.page.getByRole('button', { name: 'Завершити рівень' });
  }

  /** The confirming button «Так, завершити». */
  confirmComplete(): Locator {
    this.ukOnly('confirmComplete');
    return this.page.getByRole('button', { name: 'Так, завершити' });
  }

  /** The waiting view heading «Рівень завершено». */
  waitingHeading(): Locator {
    this.ukOnly('waitingHeading');
    return this.page.getByRole('heading', { name: 'Рівень завершено' });
  }

  /** The final view heading «Підсумки». */
  finalHeading(): Locator {
    this.ukOnly('finalHeading');
    return this.page.getByRole('heading', { name: 'Підсумки' });
  }

  /** A place line of the final view («Місце в загальному рейтингу», «Місце за якістю», «Місце за швидкістю»). */
  finalPlace(label: 'Місце в загальному рейтингу' | 'Місце за якістю' | 'Місце за швидкістю'): Locator {
    this.ukOnly('finalPlace');
    return this.page.getByText(label, { exact: true }).locator('..');
  }

  /** The heading «Заняття скасовано» of a cancelled session. */
  cancelled(): Locator {
    this.ukOnly('cancelled');
    return this.page.getByText('Заняття скасовано');
  }
}
