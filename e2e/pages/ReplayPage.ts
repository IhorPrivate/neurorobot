import type { Locator, Page } from '@playwright/test';

/** The replay of an own attempt, `/player/history/:attemptId`: step list and the math of a step. */
export class ReplayPage {
  constructor(private readonly page: Page) {}

  /** Opens a replay by attempt id with a full page load. */
  async open(attemptId: string): Promise<void> {
    await this.page.goto(`/player/history/${attemptId}`);
  }

  /** The heading of the replay. */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1 });
  }

  /** The link «До списку спроб». */
  back(): Locator {
    return this.page.getByRole('link', { name: 'До списку спроб' });
  }

  /** The replay controls group «Керування повтором». */
  controls(): Locator {
    return this.page.getByRole('group', { name: 'Керування повтором' });
  }

  /** The button «Наступний крок». */
  next(): Locator {
    return this.controls().getByRole('button', { name: 'Наступний крок' });
  }

  /** The button «Попередній крок». */
  previous(): Locator {
    return this.controls().getByRole('button', { name: 'Попередній крок' });
  }

  /** The step slider (its accessible name is the position text «Крок k з n»). */
  slider(): Locator {
    return this.controls().getByRole('slider');
  }

  /** The step position text «Крок k з n». */
  position(): Locator {
    return this.controls().getByText(/^Крок \d+ з \d+$/);
  }

  /** The details section of the shown step: events and the Q scores. */
  stepDetails(): Locator {
    return this.page.getByRole('region', { name: /^Крок \d+/ });
  }

  /** The Q scores of the shown step, one list item per action. */
  stepScores(): Locator {
    return this.stepDetails().getByRole('listitem').filter({ hasText: /\d[.,]\d/ });
  }

  /** The button that opens or closes the math of the step («Показати математику»). */
  mathToggle(): Locator {
    return this.page.getByRole('button', { name: /математику/ });
  }

  /**
   * The scores of the math view, under «Оцінки дій за розрахунком»: list items of the form «Вперед: 0,50».
   * (The step details list the same numbers as «Вперед0,50», without the colon, and the mistake lines have no decimals.)
   */
  mathScores(): Locator {
    return this.page.getByRole('listitem').filter({ hasText: /^[^:]+: [−]?\d+,\d{2}/ });
  }

  /** Moves to the step n (1-based) by pressing «Наступний крок» from the start. */
  async goToStep(stepNo: number): Promise<void> {
    for (let step = 0; step < stepNo; step += 1) await this.next().click();
  }
}
