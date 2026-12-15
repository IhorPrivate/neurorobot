import type { Locator, Page } from '@playwright/test';

import type { Lang } from '../support/language';

/** The texts of the controls and the join panel that the English cases use (`ADMIN_TEXTS.CONTROLS`, `.CONFIRM`, `.JOIN` of the dictionaries). */
const TEXTS = {
  uk: { controls: 'Керування заняттям', start: 'Почати', pause: 'Пауза для всіх', yes: 'Так', join: 'Підключення до заняття', participants: 'Учасники', rotate: 'Нове посилання для проєктора' },
  en: { controls: 'Lesson controls', start: 'Start', pause: 'Pause for everyone', yes: 'Yes', join: 'Joining the lesson', participants: 'Participants', rotate: 'New projector link' },
} as const;

/**
 * The teacher's home page `/admin`: create form, session controls with the confirm dialog, lesson
 * timer, join panel, participant table and analytics. Locators and intents only; texts are copied
 * from frontend/src/constants/adminTexts.ts and adminBoardTexts.ts.
 */
export class AdminHomePage {
  private readonly t: (typeof TEXTS)[Lang];

  /**
   * @param page - the page
   * @param lang - the interface language of the page (Ukrainian by default); only the start and pause buttons, the confirm
   *   button and the projector link controls also speak English, the rest of this class is Ukrainian
   */
  constructor(
    private readonly page: Page,
    lang: Lang = 'uk',
  ) {
    this.t = TEXTS[lang];
  }

  /** Opens `/admin` by a full page load. */
  async open(): Promise<void> {
    await this.page.goto('/admin');
  }

  // ---- frame ----------------------------------------------------------------------------------

  /** The frame heading «Панель вчителя». */
  title(): Locator {
    return this.page.getByText('Панель вчителя').first();
  }

  /** The button «Вийти». */
  logout(): Locator {
    return this.page.getByRole('button', { name: 'Вийти' });
  }

  /** The nav link «Рейтинг». */
  leaderboardLink(): Locator {
    return this.page.getByRole('navigation', { name: 'Розділи' }).getByRole('link', { name: 'Рейтинг' });
  }

  /** The nav link «Заняття». */
  sessionLink(): Locator {
    return this.page.getByRole('navigation', { name: 'Розділи' }).getByRole('link', { name: 'Заняття' });
  }

  // ---- create form ----------------------------------------------------------------------------

  /** The world radio of the create form by a part of its title. */
  world(title: string | RegExp): Locator {
    return this.page.getByRole('radio', { name: title });
  }

  /** The button «Створити заняття». */
  create(): Locator {
    return this.page.getByRole('button', { name: 'Створити заняття' });
  }

  /** The status heading of the live session («Збір класу», «Триває: …», «Заняття завершено»). */
  status(text: string | RegExp): Locator {
    return this.page.getByRole('heading', { level: 2, name: text });
  }

  // ---- controls -------------------------------------------------------------------------------

  private controls(): Locator {
    return this.page.getByRole('region', { name: this.t.controls });
  }

  /** The button «Почати». */
  start(): Locator {
    return this.controls().getByRole('button', { name: this.t.start, exact: true });
  }

  /** The button «Пауза для всіх». */
  pause(): Locator {
    return this.controls().getByRole('button', { name: this.t.pause });
  }

  /** The button «Продовжити». */
  resume(): Locator {
    return this.controls().getByRole('button', { name: 'Продовжити', exact: true });
  }

  /** The button «Відкрити рівень 2». */
  unlock(): Locator {
    return this.controls().getByRole('button', { name: 'Відкрити рівень 2' });
  }

  /** The button «Завершити заняття». */
  finish(): Locator {
    return this.controls().getByRole('button', { name: 'Завершити заняття' });
  }

  /** The button «Скасувати заняття». */
  cancel(): Locator {
    return this.controls().getByRole('button', { name: 'Скасувати заняття' });
  }

  /** The field «Повідомлення учням (необов’язково)». */
  pauseMessage(): Locator {
    return this.controls().getByLabel('Повідомлення учням (необов’язково)');
  }

  /** The notice «Заняття на паузі» of the controls. */
  pauseNotice(): Locator {
    return this.controls().getByText('Заняття на паузі');
  }

  /** The result line of the last command: the second live region of the controls (the first is the pause notice). */
  commandResult(): Locator {
    return this.controls().getByRole('status').last();
  }

  /** The confirm dialog by its title, for example «Завершити заняття?». */
  confirmDialog(title: string): Locator {
    return this.page.getByRole('dialog', { name: title });
  }

  /** The button «Так» of the confirm dialog. */
  confirmYes(): Locator {
    return this.page.getByRole('button', { name: this.t.yes, exact: true });
  }

  /** The button «Ні, повернутися» of the confirm dialog. */
  confirmNo(): Locator {
    return this.page.getByRole('button', { name: 'Ні, повернутися' });
  }

  /** Presses a control and confirms in the dialog that follows. */
  async confirmed(button: Locator): Promise<void> {
    await button.click();
    await this.confirmYes().click();
  }

  // ---- timer ----------------------------------------------------------------------------------

  /** The timer group «Час заняття». */
  timer(): Locator {
    return this.page.getByRole('region', { name: 'Час заняття' });
  }

  /** The whole «Минуло» line, for example «Минуло 0:12» (the paragraph that holds the label and the value). */
  elapsed(): Locator {
    return this.timer().getByRole('paragraph').filter({ hasText: /^Минуло/ });
  }

  /** The «Залишилося» line. */
  remaining(): Locator {
    return this.timer().getByText(/Залишилося|Час вийшов/).first();
  }

  // ---- join panel -----------------------------------------------------------------------------

  private join(): Locator {
    return this.page.getByRole('region', { name: this.t.join });
  }

  /** The session code in the join panel. */
  code(): Locator {
    return this.join().locator('strong');
  }

  /** The QR code of the student link. */
  qr(): Locator {
    return this.join().getByRole('img', { name: 'QR-код для входу учнів' });
  }

  /** The link for pupils (its `href` is the join URL). */
  studentLink(): Locator {
    return this.join().getByRole('link').first();
  }

  /** The projector link shown once (its `href` carries the token fragment). */
  screenLink(): Locator {
    return this.join().getByRole('link', { name: /\/screen\// });
  }

  /** The button «Сховати» of the projector link. */
  hideScreenLink(): Locator {
    return this.join().getByRole('button', { name: 'Сховати' });
  }

  /** The button «Нове посилання для проєктора» (confirm with {@link confirmYes}). */
  rotate(): Locator {
    return this.join().getByRole('button', { name: this.t.rotate });
  }

  // ---- participants and analytics -------------------------------------------------------------

  /** The participant table «Учасники». */
  participants(): Locator {
    return this.page.getByRole('table', { name: this.t.participants });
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

  /** The analytics section «Аналітика». */
  analytics(): Locator {
    return this.page.getByRole('region', { name: 'Аналітика' });
  }

  /** One analytics line by its label, for example «Підключилися». */
  analyticsLine(label: string): Locator {
    return this.analytics().getByText(label).locator('..');
  }
}
