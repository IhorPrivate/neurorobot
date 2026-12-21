import type { Locator, Page, Response } from '@playwright/test';

/** Direction of a swipe: `left` turns to the next slide, `right` to the previous one, `down` is a vertical scroll. */
export type SwipeDirection = 'left' | 'right' | 'down';

/**
 * The guide deck (`/guide/*`): locators and intents only, no assertions. Shared by the pupil's guide (feature 22) and the
 * lecturer's view (feature 23). The button names are the texts of both languages (copied from the guide dictionaries).
 */
export class GuidePage {
  constructor(private readonly page: Page) {}

  /** Opens a path by a full page load, as a reload or a shared link does. */
  async open(path: string): Promise<Response | null> {
    return this.page.goto(path);
  }

  /** The deck root. */
  deck(): Locator {
    return this.page.getByTestId('guide-deck');
  }

  /** The slide on screen. */
  slide(): Locator {
    return this.page.getByTestId('guide-slide');
  }

  /** The title of the slide: its level-1 heading. */
  title(): Locator {
    return this.page.getByRole('heading', { level: 1 });
  }

  /** The `2 / 6` position text. */
  position(): Locator {
    return this.page.getByTestId('guide-position');
  }

  /** The progress bar. */
  progress(): Locator {
    return this.page.getByRole('progressbar');
  }

  /** The visual (illustration or widget) of the slide. */
  visual(): Locator {
    return this.page.getByTestId('guide-visual');
  }

  /** The bottom button «Назад» / «Back». */
  prev(): Locator {
    return this.page.getByRole('navigation').getByRole('button', { name: /^(Назад|Back)$/ });
  }

  /** The bottom button «Далі» / «Next». */
  next(): Locator {
    return this.page.getByRole('navigation').getByRole('button', { name: /^(Далі|Next)$/ });
  }

  /** The link that replaces «Далі» on the last slide, found by its visible name. */
  finish(name: string | RegExp): Locator {
    return this.page.getByRole('link', { name });
  }

  /** A mouse drag of 200 px across the slide: `left` and `right` are horizontal, `down` is vertical. */
  async swipe(direction: SwipeDirection): Promise<void> {
    const box = await this.slide().boundingBox();
    if (box === null) throw new Error('the slide has no box');
    const centerX = box.x + box.width / 2;
    const centerY = box.y + box.height / 2;
    const vector = { left: [-100, 0], right: [100, 0], down: [0, 100] }[direction];
    const [dx = 0, dy = 0] = vector;
    await this.page.mouse.move(centerX - dx, centerY - dy);
    await this.page.mouse.down();
    await this.page.mouse.move(centerX + dx, centerY + dy, { steps: 8 });
    await this.page.mouse.up();
  }
}
