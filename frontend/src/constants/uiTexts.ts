import { LANGUAGE } from '@/utils/language';

import type { RobotState } from '@/types/scene';

import * as en from './texts/en/uiTexts';
import type { TextShape } from './texts/shape';
import * as uk from './texts/uk/uiTexts';

const D = LANGUAGE === 'en' ? en : uk;

/** Tabs of the player screen: map, the robot's brain, history of attempts. */
export const PLAYER_TABS = [
  { id: 'map', label: D.PLAYER_TAB_LABELS.map },
  { id: 'brain', label: D.PLAYER_TAB_LABELS.brain },
  { id: 'history', label: D.PLAYER_TAB_LABELS.history },
] as const;

/** Id of a player tab. */
export type PlayerTabId = (typeof PLAYER_TABS)[number]['id'];

/** Text label of every robot state; shown as text, never only as colour or animation. */
export const ROBOT_STATES: Record<RobotState, string> = D.ROBOT_STATES;

/** Texts of the map, replay, layout and board components. */
export const UI_TEXTS: TextShape<typeof uk.UI_TEXTS> = D.UI_TEXTS;
