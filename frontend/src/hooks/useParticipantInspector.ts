import { FEATURE } from '@/constants/features';
import type { ApiProblem } from '@/services/httpClient';
import type {
  AttemptDto,
  AttemptReplay,
  AttemptStepDto,
  ModelDto,
  ModelVersionSummaryDto,
} from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/** Result of `useParticipantInspector`. */
export interface UseParticipantInspectorResult {
  model: ModelDto | null;
  versions: ModelVersionSummaryDto[];
  attempts: AttemptDto[];
  /** The replay opened with `openReplay`, or null. */
  replay: AttemptReplay | null;
  openReplay: (attemptId: string) => void;
  /** Steps of the participant's running attempt, from the admin topic. */
  liveSteps: AttemptStepDto[];
  loading: boolean;
  error: ApiProblem | null;
}

/**
 * Read-only view of one participant for the teacher: model, versions, attempts, replay.
 *
 * @param sessionId - id of the session
 * @param participantId - id of the participant
 * @returns the participant's data and the request state
 * @throws Error not implemented in the skeleton: feature/14-admin-app
 */
export function useParticipantInspector(sessionId: string, participantId: string): UseParticipantInspectorResult {
  return notImplemented(FEATURE.ADMIN_APP, sessionId, participantId);
}
