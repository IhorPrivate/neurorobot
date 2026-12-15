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

  /** The link «К списку попыток». */
  back(): Locator {
    return this.page.getByRole('link', { name: 'К списку попыток' });
  }

  /** The replay controls group «Управление повтором». */
  controls(): Locator {
    return this.page.getByRole('group', { name: 'Управление повтором' });
  }

  /** The button «Следующий шаг». */
  next(): Locator {
    return this.controls().getByRole('button', { name: 'Следующий шаг' });
  }

  /** The button «Предыдущий шаг». */
  previous(): Locator {
    return this.controls().getByRole('button', { name: 'Предыдущий шаг' });
  }

  /** The step slider (its accessible name is the position text «Шаг k из n»). */
  slider(): Locator {
    return this.controls().getByRole('slider');
  }

  /** The step position text «Шаг k из n». */
  position(): Locator {
    return this.controls().getByText(/^Шаг \d+ из \d+$/);
  }

  /** The details section of the shown step: events and the Q scores. */
  stepDetails(): Locator {
    return this.page.getByRole('region', { name: /^Шаг \d+/ });
  }

  /** The Q scores of the shown step, one list item per action. */
  stepScores(): Locator {
    return this.stepDetails().getByRole('listitem').filter({ hasText: /\d[.,]\d/ });
  }

  /** The button that opens or closes the math of the step («Показать математику»). */
  mathToggle(): Locator {
    return this.page.getByRole('button', { name: /математику/ });
  }

  /**
   * The scores of the math view, under «Оценки действий по расчёту»: list items of the form «Forward: 0,50».
   * (The step details list the same numbers as «Forward0,50», without the colon, and the mistake lines have no decimals.)
   */
  mathScores(): Locator {
    return this.page.getByRole('listitem').filter({ hasText: /^[^:]+: [−]?\d+,\d{2}/ });
  }

  /** Moves to the step n (1-based) by pressing «Следующий шаг» from the start. */
  async goToStep(stepNo: number): Promise<void> {
    for (let step = 0; step < stepNo; step += 1) await this.next().click();
  }
}
