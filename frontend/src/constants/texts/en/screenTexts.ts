/** English texts of the projector page (`/screen/:sessionId`). */
export const SCREEN_TEXTS = {
  TITLE: 'NeuroRobot',
  CONNECTING: 'Connecting the screen…',
  NOT_CONNECTED: 'The screen is not connected or the link is out of date. Open the current projector link in the teacher’s panel.',
  TOKEN_INVALID:
    'This projector link is no longer valid: the teacher may have issued a new one. Open the current link in the teacher’s panel.',
  NOT_FOUND: 'The lesson was not found or has already been deleted.',
  WAITING: 'Waiting for the lesson to start',
  JOIN_HINT: 'Scan the QR code or open the link and enter the code',
  JOIN_CODE: 'Lesson code',
  QR_LABEL: 'QR code to join the game',
  HEAD_COUNT: (n: number): string => `Joined: ${String(n)}`,
  STAGES: { 1: 'Stage 1 — Architect', 2: 'Stage 2 — Trainer', 3: 'Final' },
  PAUSED: 'Paused',
  PAGE: (k: number, n: number): string => `Page ${String(k)} of ${String(n)}`,
  WINNERS: 'Winners',
  PLACE: (n: number): string => `Place ${String(n)}`,
  FINAL_PENDING: 'Counting up the results…',
  CANCELLED: 'The lesson was cancelled by the teacher',
} as const;
