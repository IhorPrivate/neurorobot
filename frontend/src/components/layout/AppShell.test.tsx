import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';

import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { AppShell } from './AppShell';

const shellStyles = readFileSync(resolve(process.cwd(), 'src/components/layout/AppShell.module.scss'), 'utf8');

describe('AppShell', () => {
  // Red when a region is not rendered, or is rendered outside the order header, banner, content, tabs, action.
  it('T59b AppShell renders header, banner, content, tabs and action regions in order; absent regions are not drawn', () => {
    const full = render(
      <AppShell header={<h1>Шапка</h1>} banner={<p>Баннер</p>} tabs={<nav>Вкладки</nav>} action={<button type="button">Действие</button>} variant="projector">
        <p>Содержимое</p>
      </AppShell>,
    );
    const order = ['Шапка', 'Баннер', 'Содержимое', 'Вкладки', 'Действие'].map((text) => screen.getByText(text));
    order.forEach((element, i) => {
      const next = order[i + 1];
      if (next) expect(element.compareDocumentPosition(next) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    });
    expect(screen.getByRole('main')).toHaveTextContent('Содержимое');
    expect(full.container.firstElementChild).toHaveAttribute('data-variant', 'projector');
    full.unmount();

    const bare = render(
      <AppShell>
        <p>Только содержимое</p>
      </AppShell>,
    );
    expect(bare.container.querySelectorAll('header, nav')).toHaveLength(0);
    expect(bare.container.firstElementChild).toHaveAttribute('data-variant', 'phone');
    expect(bare.container.firstElementChild?.children).toHaveLength(1);
  });

  // Red when the shell grows with its content again: the action area would fall below the fold.
  it('T59c the shell has a fixed viewport height and a scrolling main', () => {
    const block = (selector: string): string => new RegExp(`${selector.replace('.', '\\.')}\\s*\\{[^}]*\\}`).exec(shellStyles)?.[0] ?? '';

    expect(block('.shell')).toContain('height: 100dvh');
    expect(block('.shell')).not.toContain('min-height: 100dvh');
    expect(block('.main')).toContain('overflow-y: auto');
  });
});
