import type { Locator, Page } from '@playwright/test';

/** The teacher's read-only inspector of one participant, `/admin/participants/:participantId`: model, versions, attempts, replay. */
export class AdminInspectorPage {
  constructor(private readonly page: Page) {}

  /** Opens the inspector by a full page load. */
  async open(participantId: string): Promise<void> {
    await this.page.goto(`/admin/participants/${participantId}`);
  }

  /** The heading with the participant's alias. */
  heading(): Locator {
    return this.page.getByRole('heading', { level: 1 });
  }

  /** The link «До учасників». */
  back(): Locator {
    return this.page.getByRole('link', { name: 'До учасників' });
  }

  /** The model section «Модель учасника». */
  model(): Locator {
    return this.page.getByRole('region', { name: 'Модель учасника' });
  }

  /** The network graph «Нейромережа учасника». */
  graph(): Locator {
    return this.page.getByRole('img', { name: 'Нейромережа учасника' });
  }

  /** The version rows of «Версії». */
  versions(): Locator {
    return this.model().getByRole('listitem');
  }

  /** The button «Порівняти» of the version row that contains the text. */
  compare(text: string | RegExp): Locator {
    return this.versions().filter({ hasText: text }).getByRole('button', { name: 'Порівняти' });
  }

  /** The button «Порівняти з попередньою» that resets the comparison. */
  resetCompare(): Locator {
    return this.model().getByRole('button', { name: 'Порівняти з попередньою' });
  }

  /** The note «Архітектури різні — ваги порівняти не можна» or the diff note, by text. */
  note(text: string | RegExp): Locator {
    return this.page.getByText(text);
  }

  /** The attempts table «Спроби». */
  attempts(): Locator {
    return this.page.getByRole('table', { name: 'Спроби' });
  }

  /** The attempt rows (without the header). */
  attemptRows(): Locator {
    return this.attempts().locator('tbody tr');
  }

  /** The button «Повтор» of the n-th attempt row (0-based). */
  replayButton(index: number): Locator {
    return this.attemptRows().nth(index).getByRole('button', { name: 'Повтор' });
  }

  /** The live section «Спроба триває зараз» with its map and the step count «Кроків: n». */
  live(): Locator {
    return this.page.getByText('Спроба триває зараз');
  }

  /** The step count of the live attempt. */
  liveSteps(): Locator {
    return this.page.getByText(/^Кроків: \d+$/);
  }

  /** The replay section «Повтор спроби». */
  replay(): Locator {
    return this.page.getByText('Повтор спроби');
  }

  /** The read-only notice «Лише перегляд». */
  readOnly(): Locator {
    return this.page.getByText('Лише перегляд');
  }
}
