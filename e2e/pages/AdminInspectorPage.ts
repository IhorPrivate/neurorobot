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

  /** The link «К участникам». */
  back(): Locator {
    return this.page.getByRole('link', { name: 'К участникам' });
  }

  /** The model section «Модель участника». */
  model(): Locator {
    return this.page.getByRole('region', { name: 'Модель участника' });
  }

  /** The network graph «Нейросеть участника». */
  graph(): Locator {
    return this.page.getByRole('img', { name: 'Нейросеть участника' });
  }

  /** The version rows of «Версии». */
  versions(): Locator {
    return this.model().getByRole('listitem');
  }

  /** The button «Сравнить» of the version row that contains the text. */
  compare(text: string | RegExp): Locator {
    return this.versions().filter({ hasText: text }).getByRole('button', { name: 'Сравнить' });
  }

  /** The button «Сравнить с предыдущей» that resets the comparison. */
  resetCompare(): Locator {
    return this.model().getByRole('button', { name: 'Сравнить с предыдущей' });
  }

  /** The note «Архитектуры разные — веса сравнить нельзя» or the diff note, by text. */
  note(text: string | RegExp): Locator {
    return this.page.getByText(text);
  }

  /** The attempts table «Попытки». */
  attempts(): Locator {
    return this.page.getByRole('table', { name: 'Попытки' });
  }

  /** The attempt rows (without the header). */
  attemptRows(): Locator {
    return this.attempts().locator('tbody tr');
  }

  /** The button «Повтор» of the n-th attempt row (0-based). */
  replayButton(index: number): Locator {
    return this.attemptRows().nth(index).getByRole('button', { name: 'Повтор' });
  }

  /** The live section «Идёт попытка сейчас» with its map and the step count «Шагов: n». */
  live(): Locator {
    return this.page.getByText('Идёт попытка сейчас');
  }

  /** The step count of the live attempt. */
  liveSteps(): Locator {
    return this.page.getByText(/^Шагов: \d+$/);
  }

  /** The replay section «Повтор попытки». */
  replay(): Locator {
    return this.page.getByText('Повтор попытки');
  }

  /** The read-only notice «Только просмотр». */
  readOnly(): Locator {
    return this.page.getByText('Только просмотр');
  }
}
