import { useCallback, useState } from 'react';
import { useNavigate } from 'react-router';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { ROUTES } from '@/constants/routes';
import { useRecover } from '@/hooks/useRecover';
import { isApiProblem } from '@/services/httpClient';
import {
  isRecoveryCode,
  isSessionCode,
  joinErrorTexts,
  normaliseRecoveryCode,
  normaliseSessionCode,
} from '@/utils/joinValidation';

/** View model of the recovery page. */
export interface UseRecoverPageResult {
  sessionCode: string;
  recoveryCode: string;
  sessionCodeError: string | null;
  recoveryCodeError: string | null;
  /** Answer of the server or the network text. */
  generalError: string | null;
  recovering: boolean;
  onSessionCode: (value: string) => void;
  onRecoveryCode: (value: string) => void;
  submit: (event?: { preventDefault: () => void }) => void;
}

/**
 * The recovery page: two codes, the check and the return to the game.
 *
 * @returns what `RecoverPage` draws
 */
export function useRecoverPage(): UseRecoverPageResult {
  const navigate = useNavigate();
  const { recover, recovering } = useRecover();
  const [sessionCode, setSessionCode] = useState('');
  const [recoveryCode, setRecoveryCode] = useState('');
  const [checked, setChecked] = useState(false);
  const [generalError, setGeneralError] = useState<string | null>(null);

  const onSessionCode = useCallback((value: string) => {
    setSessionCode(normaliseSessionCode(value));
    setGeneralError(null);
  }, []);
  const onRecoveryCode = useCallback((value: string) => {
    setRecoveryCode(normaliseRecoveryCode(value));
    setGeneralError(null);
  }, []);

  const submit = useCallback((event?: { preventDefault: () => void }) => {
    event?.preventDefault();
    setChecked(true);
    if (!isSessionCode(sessionCode) || !isRecoveryCode(recoveryCode)) return;
    setGeneralError(null);
    recover(sessionCode, recoveryCode).then(
      () => {
        void navigate(ROUTES.PLAYER_PLAY);
      },
      (caught: unknown) => {
        const texts = joinErrorTexts(isApiProblem(caught) ? caught : null);
        setGeneralError(texts.general ?? texts.code ?? texts.alias ?? texts.robotName);
      },
    );
  }, [sessionCode, recoveryCode, recover, navigate]);

  return {
    sessionCode,
    recoveryCode,
    sessionCodeError: checked && !isSessionCode(sessionCode) ? SHELL_TEXTS.RECOVER.CODE_INVALID : null,
    recoveryCodeError: checked && !isRecoveryCode(recoveryCode) ? SHELL_TEXTS.RECOVER.RECOVERY_CODE_INVALID : null,
    generalError,
    recovering,
    onSessionCode,
    onRecoveryCode,
    submit,
  };
}
