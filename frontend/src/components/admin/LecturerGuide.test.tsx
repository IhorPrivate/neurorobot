import { render, screen } from '@testing-library/react';
import type { ReactElement, ReactNode } from 'react';
import { MemoryRouter } from 'react-router';
import { describe, expect, it } from 'vitest';

import { LESSON_GUIDE_SLIDES } from '@/constants/guideLesson';
import { GUIDE_NOTES_TEXTS } from '@/constants/guideNotesTexts';
import { useLecturerGuide } from '@/hooks/useLecturerGuide';

import { LecturerGuide } from './LecturerGuide';

/** The view model of the real hook, so the component gets what the page gives it. */
function Harness({ remote }: { remote?: ReactNode }): ReactElement {
  const vm = useLecturerGuide();
  return <LecturerGuide {...vm} remote={remote} />;
}

describe('LecturerGuide', () => {
  // Red when the `remote` prop is dropped (the node never renders) or the slot is rendered without it (an empty `guide-remote` is in the document).
  it('L14 renders the remote node inside guide-remote, above the tabs; without it there is no guide-remote', () => {
    const { unmount } = render(
      <MemoryRouter initialEntries={['/admin/guide']}>
        <Harness remote={<button type="button">projector remote</button>} />
      </MemoryRouter>,
    );

    const slot = screen.getByTestId('guide-remote');
    expect(slot).toContainElement(screen.getByRole('button', { name: 'projector remote' }));
    expect(slot.compareDocumentPosition(screen.getByRole('tablist', { name: GUIDE_NOTES_TEXTS.VIEW.TABS })) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy();
    expect(screen.getByRole('heading', { level: 1 }).textContent).toBe(LESSON_GUIDE_SLIDES[0].text.TITLE);
    unmount();

    for (const remote of [undefined, null]) {
      const view = render(
        <MemoryRouter initialEntries={['/admin/guide']}>
          <Harness remote={remote} />
        </MemoryRouter>,
      );
      expect(screen.queryByTestId('guide-remote'), `remote ${String(remote)}`).not.toBeInTheDocument();
      expect(screen.getByTestId('guide-lecturer')).toBeInTheDocument();
      view.unmount();
    }
  });
});
