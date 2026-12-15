import type { Locator, Page } from '@playwright/test';

/**
 * The pupil's play page `/player/play`: lobby, the two levels, waiting and final views. Locators and
 * intents only; texts are copied from frontend/src/constants (playerTexts, architectTexts, trainerTexts, networkTexts).
 */
export class PlayPage {
  constructor(private readonly page: Page) {}

  /** Opens the page by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/player/play');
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

  /** The level line «Уровень: Архитектор» or «Уровень: Тренер». */
  level(title: 'Архитектор' | 'Тренер'): Locator {
    return this.page.getByText(`Уровень: ${title}`);
  }

  private stat(label: string): Locator {
    return this.page.locator('div:has(> dt)').filter({ hasText: label }).getByRole('definition');
  }

  /** The value of «Зачётные запуски», for example «1 из 3». */
  attempts(): Locator {
    return this.stat('Зачётные запуски');
  }

  /** The value of «Очки развития» (the balance). */
  balance(): Locator {
    return this.stat('Очки развития');
  }

  // ---- shell: tabs, pause, connection, locks --------------------------------------------------

  /** One tab of «Разделы игры»: «Карта», «Мозг» or «История». */
  tab(name: 'Карта' | 'Мозг' | 'История'): Locator {
    return this.page.getByRole('tab', { name });
  }

  /** Opens a tab. */
  async openTab(name: 'Карта' | 'Мозг' | 'История'): Promise<void> {
    await this.tab(name).click();
  }

  /** The pause overlay: the live region that shows «Пауза» and the teacher's message. */
  pauseOverlay(): Locator {
    return this.page.getByRole('status').filter({ hasText: 'Пауза' });
  }

  /** The lock reason shown under a disabled button because of the pause. */
  pauseLock(): Locator {
    return this.page.getByText('Пауза: преподаватель остановил игру.').first();
  }

  /** The offline lock reason «Нет интернета: действия включатся, когда связь вернётся.». */
  offlineLock(): Locator {
    return this.page.getByText('Нет интернета: действия включатся, когда связь вернётся.').first();
  }

  /** The alert under an action after a lost answer or a refusal (`role=alert`). */
  message(): Locator {
    return this.page.getByRole('alert');
  }

  // ---- lobby --------------------------------------------------------------------------------

  /** The heading «Ждём начала занятия» of the lobby. */
  lobbyHeading(): Locator {
    return this.page.getByRole('heading', { name: 'Ждём начала занятия' });
  }

  /** The line «Твой робот: {robotName}». */
  robotLine(robotName: string): Locator {
    return this.page.getByText(`Твой робот: ${robotName}`);
  }

  /** The button «Я готов» (or «Я ещё не готов» once ready). */
  readyButton(): Locator {
    return this.page.getByRole('button', { name: /^Я (ещё не )?готов$/ });
  }

  // ---- attempt panel (tab «Карта») -------------------------------------------------------------

  /** The attempt panel «Зачётный запуск». */
  attemptPanel(): Locator {
    return this.page.getByRole('region', { name: 'Зачётный запуск' });
  }

  /** The start button «Запустить зачёт» (with «(осталось N)» once a run was used). */
  startAttempt(): Locator {
    return this.page.getByRole('button', { name: /^Запустить зачёт/ });
  }

  /** The text «Робот едет сам» while a run goes. */
  running(): Locator {
    return this.page.getByText('Робот едет сам').first();
  }

  /** The step line «Шаг k» of a run; once a step exists the paragraph reads «Шаг k · действие», so only the beginning is matched. */
  step(): Locator {
    return this.page.getByText(/^Шаг \d+/);
  }

  /** The result card of the last run; its accessible name is the headline. */
  resultCard(): Locator {
    return this.attemptPanel().locator('section[data-outcome]');
  }

  /** The score line of the result card by label: «Качество», «Скорость» or «Баллы». */
  score(label: 'Качество' | 'Скорость' | 'Баллы'): Locator {
    return this.resultCard().getByText(label, { exact: true }).locator('..');
  }

  /** The text «Новый рекорд!». */
  newBest(): Locator {
    return this.page.getByText('Новый рекорд!');
  }

  /** The map of the level, a group named «Карта уровня «…»». */
  map(): Locator {
    return this.page.getByRole('group', { name: /^Карта уровня/ });
  }

  /** The rules section «Как считаются баллы». */
  rules(): Locator {
    return this.page.getByText('Как считаются баллы');
  }

  // ---- architecture (level 1, tab «Мозг») -----------------------------------------------------

  /** The radio of one architecture choice; the label is matched as a substring. */
  architectureChoice(label: string | RegExp): Locator {
    return this.page.getByRole('group', { name: 'Выбери архитектуру' }).getByRole('radio', { name: label });
  }

  /** All the choices of «Выбери архитектуру». */
  architectureChoices(): Locator {
    return this.page.getByRole('group', { name: 'Выбери архитектуру' }).getByRole('radio');
  }

  /** The button «Собрать сеть». */
  applyArchitecture(): Locator {
    return this.page.getByRole('button', { name: 'Собрать сеть' });
  }

  /** The graph of the network, an `svg` named «Схема сети робота» or «Схема нейросети робота». */
  graph(): Locator {
    return this.page.getByRole('img', { name: /Схема (сети|нейросети) робота/ });
  }

  /** The selectable connections of the graph (buttons «A → B, вес …»). */
  graphEdges(): Locator {
    return this.page.getByRole('button', { name: /→.*вес/ });
  }

  /** A connection of the graph by the titles of its ends. */
  edge(from: string, to: string): Locator {
    return this.page.getByRole('button', { name: new RegExp(`^${from} → ${to},`) });
  }

  // ---- training panel -------------------------------------------------------------------------

  /** The radio of a training pack by a part of its title. */
  pack(title: string | RegExp): Locator {
    return this.page.getByRole('group', { name: 'Пакет обучения' }).getByRole('radio', { name: title });
  }

  /** The radio of a strategy: «Исследователь», «Осторожный» or «Ориентированный на награду». */
  strategy(title: string | RegExp): Locator {
    return this.page.getByRole('group', { name: 'Стратегия обучения' }).getByRole('radio', { name: title });
  }

  /** All the strategy radios. */
  strategies(): Locator {
    return this.page.getByRole('group', { name: 'Стратегия обучения' }).getByRole('radio');
  }

  /** The button «Начать обучение». */
  startTraining(): Locator {
    return this.page.getByRole('button', { name: 'Начать обучение' });
  }

  /** The training status line («Идёт обучение», «Обучение завершено», ...). */
  trainingStatus(text: string | RegExp): Locator {
    return this.page.getByText(text);
  }

  /** The chart «Награда и успехи по ходу обучения». */
  trainingChart(): Locator {
    return this.page.getByRole('img', { name: 'Награда и успехи по ходу обучения' });
  }

  /** The heading «Итог обучения» of the summary. */
  trainingSummary(): Locator {
    return this.page.getByRole('heading', { name: 'Итог обучения' });
  }

  /** The section «Что изменилось в весах» (before and after of the trained weights). */
  weightChanges(): Locator {
    return this.page.getByText('Что изменилось в весах');
  }

  // ---- shop, wallet, versions -----------------------------------------------------------------

  /** The shop card (list item) of a sensor by its title, for example «Danger ahead». */
  shopCard(title: string | RegExp): Locator {
    return this.page.getByRole('region', { name: 'Магазин датчиков' }).getByRole('listitem').filter({ hasText: title });
  }

  /** The button «Купить» of a shop card. */
  buy(title: string | RegExp): Locator {
    return this.shopCard(title).getByRole('button', { name: 'Купить' });
  }

  /** The mark «Куплено» of a shop card. */
  bought(title: string | RegExp): Locator {
    return this.shopCard(title).getByText('Куплено');
  }

  /** The wallet history rows (section «История очков»). */
  walletRows(): Locator {
    return this.page.getByRole('region', { name: 'История очков' }).getByRole('listitem');
  }

  /** A version row of «Версии модели» by a part of its text. */
  version(text: string | RegExp): Locator {
    return this.page.getByRole('region', { name: 'Версии модели' }).getByRole('listitem').filter({ hasText: text });
  }

  /** The button «Сравнить» of a version row. */
  compare(text: string | RegExp): Locator {
    return this.version(text).getByRole('button', { name: 'Сравнить' });
  }

  /** The button «Вернуть эту версию» of a version row. */
  rollback(text: string | RegExp): Locator {
    return this.version(text).getByRole('button', { name: 'Вернуть эту версию' });
  }

  /** The comparison text of the open version row (diff summary or the not-comparable text). */
  compareSummary(text: string | RegExp): Locator {
    return this.page.getByText(text);
  }

  // ---- weight lab (level 2) -------------------------------------------------------------------

  /** The weight lab «Ручная настройка весов». */
  weightLab(): Locator {
    return this.page.getByRole('region', { name: 'Ручная настройка весов' });
  }

  /** The editor sheet «Изменение параметра» (a modal dialog) with the slider, «Сохранить» and «Отменить». */
  editor(): Locator {
    return this.page.getByRole('dialog', { name: 'Изменение параметра' });
  }

  /** The slider of the weight editor. */
  weightSlider(): Locator {
    return this.editor().getByRole('slider');
  }

  /** The output that shows the value being edited, for example «+0,90 (положительный)». */
  weightValue(): Locator {
    return this.editor().locator('output');
  }

  /** The button «Сохранить» of the editor. */
  saveWeight(): Locator {
    return this.editor().getByRole('button', { name: 'Сохранить', exact: true });
  }

  /** The button «Отменить» of the editor. */
  discardWeight(): Locator {
    return this.editor().getByRole('button', { name: 'Отменить', exact: true });
  }

  /** The line «Несохранённых изменений: n» or «Несохранённых изменений нет». */
  draft(): Locator {
    return this.page.getByText(/Несохранённых изменений/);
  }

  /**
   * Selects a connection of the lab graph with the keyboard (focus and Enter, as the hit line of an edge offers it:
   * a pointer click may land on a neighbouring hit line where edges cross), which opens the editor sheet.
   */
  async selectEdge(from: string, to: string): Promise<void> {
    await this.edge(from, to).focus();
    await this.page.keyboard.press('Enter');
  }

  /**
   * Selects a connection, moves the slider to `value` with the keyboard and presses «Сохранить».
   * The slider is a controlled React input: `fill` would set the value behind React's back, so Home and
   * the arrow keys move it (each press is one `step`, from the minimum -1).
   */
  async setWeight(from: string, to: string, value: number, step = 0.05): Promise<void> {
    await this.selectEdge(from, to);
    const slider = this.weightSlider();
    await slider.focus();
    await slider.press('Home');
    const presses = Math.round((value + 1) / step);
    for (let press = 0; press < presses; press += 1) await slider.press('ArrowRight');
    await this.saveWeight().click();
  }

  // ---- static check (show math) ---------------------------------------------------------------

  /** The static-check section «Проверка нейросети». */
  staticCheck(): Locator {
    return this.page.getByRole('region', { name: 'Проверка нейросети' });
  }

  /** A sensor toggle by the title of the observation (pressed state in `aria-pressed`). */
  sensor(title: string | RegExp): Locator {
    return this.staticCheck().getByRole('button', { name: title }).first();
  }

  /** One value of a signed sensor group («−1», «0», «+1»). */
  sensorChoice(group: string | RegExp, label: string): Locator {
    return this.staticCheck().getByRole('group', { name: group }).getByRole('button', { name: label, exact: true });
  }

  /** The button «Проверить». */
  check(): Locator {
    return this.staticCheck().getByRole('button', { name: 'Проверить' });
  }

  /** The result line «Робот выберет: {action}». */
  checkResult(): Locator {
    return this.staticCheck().getByText(/^Робот выберет/);
  }

  /** The score lines under «Оценки действий». */
  checkScores(): Locator {
    return this.staticCheck().getByRole('listitem').filter({ hasText: /\d[.,]\d/ });
  }

  // ---- stage complete, waiting, final ---------------------------------------------------------

  /** The button «Я закончил уровень». */
  completeStage(): Locator {
    return this.page.getByRole('button', { name: 'Я закончил уровень' });
  }

  /** The confirming button «Да, закончить». */
  confirmComplete(): Locator {
    return this.page.getByRole('button', { name: 'Да, закончить' });
  }

  /** The waiting view heading «Уровень завершён». */
  waitingHeading(): Locator {
    return this.page.getByRole('heading', { name: 'Уровень завершён' });
  }

  /** The final view heading «Итоги». */
  finalHeading(): Locator {
    return this.page.getByRole('heading', { name: 'Итоги' });
  }

  /** A place line of the final view («Место в общем рейтинге», «Место по качеству», «Место по скорости»). */
  finalPlace(label: 'Место в общем рейтинге' | 'Место по качеству' | 'Место по скорости'): Locator {
    return this.page.getByText(label, { exact: true }).locator('..');
  }

  /** The heading «Занятие отменено» of a cancelled session. */
  cancelled(): Locator {
    return this.page.getByText('Занятие отменено');
  }
}
