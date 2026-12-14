import { useCallback, useEffect, useMemo, useState } from 'react';
import { useNavigate, useSearchParams } from 'react-router';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { JOIN_CODE_PARAM, ROUTES } from '@/constants/routes';
import { useJoinSession } from '@/hooks/useJoinSession';
import { isApiProblem } from '@/services/httpClient';
import { getPlayerSnapshot } from '@/services/participantService';
import type { AvatarDto } from '@/types';
import {
  AVATAR_CHOICES,
  isSessionCode,
  joinErrorTexts,
  type JoinErrorTexts,
  normaliseSessionCode,
  validateAlias,
  validateRobotName,
} from '@/utils/joinValidation';

/** The choices the customizer offers. */
export interface AvatarChoices {
  bodyColor: ReadonlyArray<AvatarDto['bodyColor']>;
  eyeStyle: ReadonlyArray<AvatarDto['eyeStyle']>;
  detail: ReadonlyArray<AvatarDto['detail']>;
}

/** View model of the join page. */
export interface UseJoinPageResult {
  step: 'form' | 'recovery';
  code: string;
  alias: string;
  robotName: string;
  avatar: AvatarDto;
  choices: AvatarChoices;
  /** World and head count of the found session; or why it cannot be joined; null before a lookup. */
  sessionLine: string | null;
  errors: JoinErrorTexts;
  joining: boolean;
  /** Shown once after a successful join. */
  recoveryCode: string | null;
  /** "Ты уже в игре как …" when the cookie still names a participant (snapshot 200); null otherwise. */
  continueLine: string | null;
  onCode: (value: string) => void;
  onAlias: (value: string) => void;
  onRobotName: (value: string) => void;
  onAvatar: (patch: Partial<AvatarDto>) => void;
  submit: (event?: { preventDefault: () => void }) => void;
  start: () => void;
}

const NO_ERRORS: JoinErrorTexts = { code: null, alias: null, robotName: null, general: null };

function pick<K extends keyof AvatarDto>(offered: readonly string[], known: ReadonlyArray<AvatarDto[K]>): Array<AvatarDto[K]> {
  const chosen = known.filter((value) => offered.includes(value));
  return chosen.length > 0 ? chosen : [...known];
}

/**
 * The join page: the code (from `?code=` too), the lookup, the customizer, the checks, the join and
 * the one-time recovery code.
 *
 * @returns what `JoinPage` draws
 */
export function useJoinPage(): UseJoinPageResult {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [code, setCode] = useState(() => normaliseSessionCode(params.get(JOIN_CODE_PARAM) ?? ''));
  const [alias, setAlias] = useState('');
  const [robotName, setRobotName] = useState('');
  const [chosen, setChosen] = useState<Partial<AvatarDto>>({});
  const [checked, setChecked] = useState(false);
  const [failure, setFailure] = useState<JoinErrorTexts>(NO_ERRORS);
  const [recoveryCode, setRecoveryCode] = useState<string | null>(null);
  const { lookup, join, joining, error } = useJoinSession(code);
  const [existing, setExisting] = useState<string | null>(null);

  // A second QR scan with a live cookie: offer the game instead of a second join (R1-12). Any
  // failure (401 without a cookie, 501, network) leaves the plain form.
  useEffect(() => {
    let cancelled = false;
    Promise.resolve()
      .then(() => getPlayerSnapshot())
      .then((snapshot) => {
        if (!cancelled) setExisting(snapshot.participant.alias);
      })
      .catch(() => undefined);
    return () => {
      cancelled = true;
    };
  }, []);

  const choices = useMemo<AvatarChoices>(() => {
    const offered = lookup?.avatarOptions;
    if (offered === undefined) return AVATAR_CHOICES;
    return {
      bodyColor: pick<'bodyColor'>(offered.bodyColors, AVATAR_CHOICES.bodyColor),
      eyeStyle: pick<'eyeStyle'>(offered.eyeStyles, AVATAR_CHOICES.eyeStyle),
      detail: pick<'detail'>(offered.details, AVATAR_CHOICES.detail),
    };
  }, [lookup]);

  const avatar = useMemo<AvatarDto>(
    () => ({
      bodyColor: chosen.bodyColor !== undefined && choices.bodyColor.includes(chosen.bodyColor) ? chosen.bodyColor : (choices.bodyColor[0] ?? 'SKY'),
      eyeStyle: chosen.eyeStyle !== undefined && choices.eyeStyle.includes(chosen.eyeStyle) ? chosen.eyeStyle : (choices.eyeStyle[0] ?? 'ROUND'),
      detail: chosen.detail !== undefined && choices.detail.includes(chosen.detail) ? chosen.detail : (choices.detail[0] ?? 'NONE'),
    }),
    [chosen, choices],
  );

  const onCode = useCallback((value: string) => {
    setCode(normaliseSessionCode(value));
    setFailure(NO_ERRORS);
  }, []);
  const onAlias = useCallback((value: string) => {
    setAlias(value);
    setFailure((previous) => ({ ...previous, alias: null }));
  }, []);
  const onRobotName = useCallback((value: string) => {
    setRobotName(value);
    setFailure((previous) => ({ ...previous, robotName: null }));
  }, []);
  const onAvatar = useCallback((patch: Partial<AvatarDto>) => {
    setChosen((previous) => ({ ...previous, ...patch }));
  }, []);

  const submit = useCallback((event?: { preventDefault: () => void }) => {
    event?.preventDefault();
    setChecked(true);
    if (!isSessionCode(code) || validateAlias(alias) !== null || validateRobotName(robotName) !== null) return;
    if (lookup !== null && !lookup.joinable) return;
    setFailure(NO_ERRORS);
    join({ alias, robotName, avatar }).then(
      (response) => {
        setRecoveryCode(response.recoveryCode);
      },
      (caught: unknown) => {
        setFailure(joinErrorTexts(isApiProblem(caught) ? caught : null));
      },
    );
  }, [code, alias, robotName, avatar, lookup, join]);

  const start = useCallback(() => {
    void navigate(ROUTES.PLAYER_PLAY);
  }, [navigate]);

  const lookupFailure = error !== null && error.code === 'SESSION_NOT_FOUND' ? joinErrorTexts(error) : NO_ERRORS;
  const errors: JoinErrorTexts = {
    code:
      failure.code ??
      lookupFailure.code ??
      (checked && !isSessionCode(code) ? SHELL_TEXTS.JOIN.CODE_INVALID : null) ??
      (lookup !== null && !lookup.joinable ? SHELL_TEXTS.JOIN.NOT_JOINABLE : null),
    alias: failure.alias ?? (checked ? validateAlias(alias) : null),
    robotName: failure.robotName ?? (checked ? validateRobotName(robotName) : null),
    general: failure.general,
  };

  return {
    step: recoveryCode === null ? 'form' : 'recovery',
    code,
    alias,
    robotName,
    avatar,
    choices,
    sessionLine:
      lookup === null ? null : SHELL_TEXTS.JOIN.SESSION_LINE(lookup.worldTitle, lookup.participantCount, lookup.maxParticipants),
    errors,
    joining,
    recoveryCode,
    continueLine: existing === null ? null : SHELL_TEXTS.JOIN.CONTINUE_LINE(existing),
    onCode,
    onAlias,
    onRobotName,
    onAvatar,
    submit,
    start,
  };
}
