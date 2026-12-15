import type { Locator, Page } from '@playwright/test';

/**
 * The teacher's home page `/admin`: create form, session controls with the confirm dialog, lesson
 * timer, join panel, participant table and analytics. Locators and intents only; texts are copied
 * from frontend/src/constants/adminTexts.ts and adminBoardTexts.ts.
 */
export class AdminHomePage {
  constructor(private readonly page: Page) {}

  /** Opens `/admin` by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/admin');
  }

  // ---- frame ----------------------------------------------------------------------------------

  /** The frame heading «Панель преподавателя». */
  title(): Locator {
    return this.page.getByText('Панель преподавателя').first();
  }

  /** The button «Выйти». */
  logout(): Locator {
    return this.page.getByRole('button', { name: 'Выйти' });
  }

  /** The nav link «Рейтинг». */
  leaderboardLink(): Locator {
    return this.page.getByRole('navigation', { name: 'Разделы' }).getByRole('link', { name: 'Рейтинг' });
  }

  /** The nav link «Занятие». */
  sessionLink(): Locator {
    return this.page.getByRole('navigation', { name: 'Разделы' }).getByRole('link', { name: 'Занятие' });
  }

  // ---- create form ----------------------------------------------------------------------------

  /** The world radio of the create form by a part of its title. */
  world(title: string | RegExp): Locator {
    return this.page.getByRole('radio', { name: title });
  }

  /** The button «Создать занятие». */
  create(): Locator {
    return this.page.getByRole('button', { name: 'Создать занятие' });
  }

  /** The status heading of the live session («Сбор класса», «Идёт: …», «Занятие завершено»). */
  status(text: string | RegExp): Locator {
    return this.page.getByRole('heading', { level: 2, name: text });
  }

  // ---- controls -------------------------------------------------------------------------------

  private controls(): Locator {
    return this.page.getByRole('region', { name: 'Управление занятием' });
  }

  /** The button «Начать». */
  start(): Locator {
    return this.controls().getByRole('button', { name: 'Начать', exact: true });
  }

  /** The button «Пауза для всех». */
  pause(): Locator {
    return this.controls().getByRole('button', { name: 'Пауза для всех' });
  }

  /** The button «Продолжить». */
  resume(): Locator {
    return this.controls().getByRole('button', { name: 'Продолжить', exact: true });
  }

  /** The button «Открыть уровень 2». */
  unlock(): Locator {
    return this.controls().getByRole('button', { name: 'Открыть уровень 2' });
  }

  /** The button «Завершить занятие». */
  finish(): Locator {
    return this.controls().getByRole('button', { name: 'Завершить занятие' });
  }

  /** The button «Отменить занятие». */
  cancel(): Locator {
    return this.controls().getByRole('button', { name: 'Отменить занятие' });
  }

  /** The field «Сообщение ученикам (необязательно)». */
  pauseMessage(): Locator {
    return this.controls().getByLabel('Сообщение ученикам (необязательно)');
  }

  /** The notice «Занятие на паузе» of the controls. */
  pauseNotice(): Locator {
    return this.controls().getByText('Занятие на паузе');
  }

  /** The result line of the last command: the second live region of the controls (the first is the pause notice). */
  commandResult(): Locator {
    return this.controls().getByRole('status').last();
  }

  /** The confirm dialog by its title, for example «Завершить занятие?». */
  confirmDialog(title: string): Locator {
    return this.page.getByRole('dialog', { name: title });
  }

  /** The button «Да» of the confirm dialog. */
  confirmYes(): Locator {
    return this.page.getByRole('button', { name: 'Да', exact: true });
  }

  /** The button «Нет, вернуться» of the confirm dialog. */
  confirmNo(): Locator {
    return this.page.getByRole('button', { name: 'Нет, вернуться' });
  }

  /** Presses a control and confirms in the dialog that follows. */
  async confirmed(button: Locator): Promise<void> {
    await button.click();
    await this.confirmYes().click();
  }

  // ---- timer ----------------------------------------------------------------------------------

  /** The timer group «Время занятия». */
  timer(): Locator {
    return this.page.getByRole('region', { name: 'Время занятия' });
  }

  /** The whole «Прошло» line, for example «Прошло 0:12» (the paragraph: its label is a span of its own, so the parent of the match). */
  elapsed(): Locator {
    return this.timer().getByText(/Прошло/).locator('..');
  }

  /** The «Осталось» line. */
  remaining(): Locator {
    return this.timer().getByText(/Осталось|Время вышло/).first();
  }

  // ---- join panel -----------------------------------------------------------------------------

  private join(): Locator {
    return this.page.getByRole('region', { name: 'Подключение к занятию' });
  }

  /** The session code in the join panel. */
  code(): Locator {
    return this.join().locator('strong');
  }

  /** The QR code of the student link. */
  qr(): Locator {
    return this.join().getByRole('img', { name: 'QR-код для входа учеников' });
  }

  /** The link for pupils (its `href` is the join URL). */
  studentLink(): Locator {
    return this.join().getByRole('link').first();
  }

  /** The projector link shown once (its `href` carries the token fragment). */
  screenLink(): Locator {
    return this.join().getByRole('link', { name: /\/screen\// });
  }

  /** The button «Скрыть» of the projector link. */
  hideScreenLink(): Locator {
    return this.join().getByRole('button', { name: 'Скрыть' });
  }

  /** The button «Новая ссылка для проектора» (confirm with {@link confirmYes}). */
  rotate(): Locator {
    return this.join().getByRole('button', { name: 'Новая ссылка для проектора' });
  }

  // ---- participants and analytics -------------------------------------------------------------

  /** The participant table «Участники». */
  participants(): Locator {
    return this.page.getByRole('table', { name: 'Участники' });
  }

  /** The rows of the participant table (without the header). */
  participantRows(): Locator {
    return this.participants().locator('tbody tr');
  }

  /** The row of one participant by alias. */
  participant(alias: string): Locator {
    return this.participantRows().filter({ has: this.page.getByRole('rowheader', { name: alias, exact: true }) });
  }

  /** The link «Модель» of a participant's row (opens the inspector). */
  inspectorLink(alias: string): Locator {
    return this.participant(alias).getByRole('link');
  }

  /** The analytics section «Аналитика». */
  analytics(): Locator {
    return this.page.getByRole('region', { name: 'Аналитика' });
  }

  /** One analytics line by its label, for example «Подключились». */
  analyticsLine(label: string): Locator {
    return this.analytics().getByText(label).locator('..');
  }
}
