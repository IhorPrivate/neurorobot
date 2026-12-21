import type { Locator, Page } from '@playwright/test';

/** The names of the toggle button in Ukrainian (`ADMIN_TEXTS.GUIDE_REMOTE.TURN_ON` and `TURN_OFF`), copied because `e2e/` never imports `frontend/src`. */
export const REMOTE_TOGGLE_UK = { on: 'Показати на проєкторі', off: 'Прибрати з проєктора' } as const;

/** The lecturer's projector remote on `/admin/guide` (`guide-remote`): locators only, no assertions. */
export class GuideRemotePanel {
  constructor(private readonly page: Page) {}

  /** The slot that holds the panel. */
  remote(): Locator {
    return this.page.getByTestId('guide-remote');
  }

  /** The panel; its `data-state` is none, loading, ended, failed, off or on. */
  panel(): Locator {
    return this.page.getByTestId('guide-remote-panel');
  }

  /** The button that shows the deck on the projector or takes it off. */
  toggle(): Locator {
    return this.page.getByTestId('guide-remote-toggle');
  }

  /** The status line. */
  status(): Locator {
    return this.page.getByTestId('guide-remote-status');
  }

  /** The retry button of a failure. */
  retry(): Locator {
    return this.page.getByTestId('guide-remote-retry');
  }

  /** Presses the right arrow: the next slide. */
  async next(): Promise<void> {
    await this.page.keyboard.press('ArrowRight');
  }
}
