import { expect, test } from '../../fixtures/roles';
import { FIRST_NOTE_UK, LecturerGuidePage } from '../../pages/LecturerGuidePage';
import { SpaPage } from '../../pages/SpaPage';

/*
 * Row L24 of the feature 23 test plan: on the real stack the logged-in teacher sees the two links and the note of slide 1, a visitor without a login
 * is sent to the login page, and the class deck loads by its address (the server's fallback) with no note. Texts are copied from the dictionaries.
 */

/** The links of the teacher's panel and the title of slide 2 (`ADMIN_TEXTS.GUIDE`, `GUIDE_LESSON_TEXTS.SLIDES.join`). */
const TEXTS = { classDeck: 'Презентація для класу', lecturer: 'Нотатки лектора', joinTitle: 'Приєднайся за QR-кодом', login: 'Вхід для вчителя' } as const;

test.describe('L24 the guide links, the guard and the class deck on the stack', () => {
  // Red when a link is missing from the panel, when `guide` is outside the gate (the visitor sees the notes), or when the server has no fallback for /guide/lesson.
  test(
    'L24 the teacher sees both links and the note of slide 1; a visitor without a login ends on /admin/login; /guide/lesson#2 answers 200, shows slide 2 and no note',
    { tag: ['@stack', '@acceptance'] },
    async ({ teacher, browser }) => {
      const lecturer = new LecturerGuidePage(teacher);

      await teacher.goto('/admin');
      await expect(teacher.getByRole('link', { name: TEXTS.classDeck })).toBeVisible();
      await expect(teacher.getByRole('link', { name: TEXTS.lecturer })).toBeVisible();

      await lecturer.open();
      await expect(lecturer.notes()).toBeVisible();
      await expect(teacher.getByText(FIRST_NOTE_UK)).toBeVisible();

      const visitorContext = await browser.newContext();
      try {
        const visitor = await visitorContext.newPage();
        await visitor.goto('/admin/guide');
        await expect(visitor).toHaveURL(/\/admin\/login/);
        await expect(visitor.getByRole('heading', { level: 1, name: TEXTS.login })).toBeVisible();
        await expect(visitor.getByTestId('guide-notes')).toHaveCount(0);

        const response = await new SpaPage(visitor).open('/guide/lesson#2');
        expect(response?.status()).toBe(200);
        await expect(visitor.getByTestId('guide-slide')).toHaveAttribute('data-slide-id', 'join');
        await expect(visitor.getByRole('heading', { level: 1, name: TEXTS.joinTitle })).toBeVisible();
        await expect(visitor.getByTestId('guide-notes')).toHaveCount(0);
        await expect(visitor.getByText(FIRST_NOTE_UK)).toHaveCount(0);
      } finally {
        await visitorContext.close();
      }
    },
  );
});
