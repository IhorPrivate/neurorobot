import { useMemo } from 'react';

import { ADMIN_BOARD_TEXTS } from '@/constants/adminBoardTexts';
import { adminInspectorPath } from '@/constants/routes';
import { useAdminContext } from '@/context/AdminContext';
import { useWorld } from '@/hooks/useWorld';
import { type ParticipantRowView, participantRowView } from '@/utils/participantView';

/** View model of `ParticipantTable`. */
export interface UseParticipantTableResult {
  title: string;
  emptyText: string;
  rows: ParticipantRowView[];
  empty: boolean;
}

/**
 * Rows of the participant table from the live dashboard, one per participant in server order.
 *
 * @returns the title, the rows with text cells and the empty flag
 */
export function useParticipantTable(): UseParticipantTableResult {
  const { dashboard } = useAdminContext();
  const { level } = useWorld();
  const participants = dashboard?.participants;
  const rows = useMemo(
    () => (participants ?? []).map((row) => participantRowView(row, level(row.stage)?.name ?? null, adminInspectorPath)),
    [participants, level],
  );
  return {
    title: ADMIN_BOARD_TEXTS.TABLE.TITLE,
    emptyText: ADMIN_BOARD_TEXTS.TABLE.EMPTY,
    rows,
    empty: rows.length === 0,
  };
}
