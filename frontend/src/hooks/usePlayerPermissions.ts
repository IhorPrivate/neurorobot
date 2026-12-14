import { usePlayerContext } from '@/context/PlayerContext';
import type { PlayerPermissionsDto } from '@/types';
import { ALL_DENIED } from '@/utils/playerGuards';

/**
 * What the participant may do now, as the server decided it.
 *
 * @returns `PlayerSnapshot.permissions`, or all denied while loading
 */
export function usePlayerPermissions(): PlayerPermissionsDto {
  return usePlayerContext().snapshot?.permissions ?? ALL_DENIED;
}
