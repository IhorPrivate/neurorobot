import { FEATURE } from '@/constants/features';
import type { PlayerPermissionsDto } from '@/types';
import { notImplemented } from '@/utils/notImplemented';

/**
 * What the participant may do now, as the server decided it.
 *
 * @returns `PlayerSnapshot.permissions`, or all denied while loading
 * @throws Error not implemented in the skeleton: feature/13-player-app
 */
export function usePlayerPermissions(): PlayerPermissionsDto {
  return notImplemented(FEATURE.PLAYER_APP);
}
