import type { ReactElement } from 'react';
import { Navigate } from 'react-router';

import { LoginForm } from '@/components/admin/LoginForm';
import { AppShell } from '@/components/layout/AppShell';
import { LanguageSwitch } from '@/components/ui/LanguageSwitch';
import { ADMIN_TEXTS } from '@/constants/adminTexts';
import { useAdminLoginPage } from '@/hooks/useAdminLoginPage';

/** `/admin/login`: the teacher's login; leaves for the page the teacher came from once logged in. */
export function AdminLoginPage(): ReactElement {
  const { checking, redirectTo, form } = useAdminLoginPage();
  if (redirectTo !== null) return <Navigate to={redirectTo} replace />;
  return (
    <AppShell>
      <LanguageSwitch />
      {checking ? (
        <p role="status" aria-live="polite">
          {ADMIN_TEXTS.LOGIN.CHECKING}
        </p>
      ) : (
        <LoginForm {...form} />
      )}
    </AppShell>
  );
}
