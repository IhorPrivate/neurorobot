/** Branches that own the frontend files the skeleton leaves as stubs (docs/architecture.md section f). */
export const FEATURE = {
  UI_KIT: 'feature/05-ui-kit',
  PLAYER_APP: 'feature/13-player-app',
  ADMIN_APP: 'feature/14-admin-app',
  SCREEN_APP: 'feature/15-screen-app',
} as const;

/** Name of a branch that owns stubbed frontend files. */
export type FeatureBranch = (typeof FEATURE)[keyof typeof FEATURE];
