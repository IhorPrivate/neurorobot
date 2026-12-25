import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { ROBOT_STATES, UI_TEXTS } from '@/constants/uiTexts';
import { useGameMap } from '@/hooks/useGameMap';
import type { AvatarDto, EnvironmentStateDto } from '@/types';
import type { RobotState } from '@/types/scene';

import styles from './GameMap.module.scss';

/** Props of `GameMap`. */
export interface GameMapProps {
  /** `WorldLevelViewDto.scene` or `AttemptReplay.scene`; validated, a bad scene shows a text, never throws. */
  scene: unknown;
  /** Null: robot at the start, nothing collected. Default null. */
  state?: EnvironmentStateDto | null;
  avatar: AvatarDto;
  /** Default `IDLE`. */
  robotState?: RobotState;
  /** Draw the visited cells; default true. */
  showPath?: boolean;
  /** Outline the cell the robot faces; default false. */
  highlightAhead?: boolean;
  /** 0 the scored map, n the practice map n of the scene; the state's own `map` wins. Default 0. */
  map?: number;
  /** Accessible name of the map. */
  title: string;
}

/** Grid world as one SVG: walls, hazards, bonuses, goal, start, visited path and the robot. */
export function GameMap({
  scene,
  state = null,
  avatar,
  robotState = 'IDLE',
  showPath = true,
  highlightAhead = false,
  map = 0,
  title,
}: GameMapProps) {
  const view = useGameMap({ scene, state, robotState, showPath, highlightAhead, map });
  if (view.kind === 'invalid') {
    return (
      <p className={styles.invalid} role="alert">
        {view.text}
      </p>
    );
  }
  const { cell } = view;
  return (
    <figure className={styles.map}>
      <svg className={styles.svg} viewBox={view.viewBox} role="group" aria-label={title}>
        <title>{title}</title>
        <rect className={styles.floor} width={view.width} height={view.height} />
        <path className={styles.grid} d={view.gridLines} />
        {view.zone === '' ? null : (
          <g aria-label={UI_TEXTS.MAP.GOAL_ZONE}>
            <title>{UI_TEXTS.MAP.GOAL_ZONE}</title>
            <path className={styles.zone} data-zone="goal-sensors" d={view.zone} />
          </g>
        )}
        {view.walls.map((m) => (
          <g key={m.key} aria-label={m.title}>
            <title>{m.title}</title>
            <rect className={styles.wall} x={m.x} y={m.y} width={cell} height={cell} />
          </g>
        ))}
        {view.hazards.map((m) => (
          <g key={m.key} aria-label={m.title}>
            <title>{m.title}</title>
            <rect className={styles.hazard} x={m.x + 2} y={m.y + 2} width={cell - 4} height={cell - 4} rx="6" />
            <text className={styles.glyph} x={m.x + cell / 2} y={m.y + cell / 2} textAnchor="middle" dominantBaseline="central">
              !
            </text>
          </g>
        ))}
        <g aria-label={view.start.title}>
          <title>{view.start.title}</title>
          <rect className={styles.start} x={view.start.x + 3} y={view.start.y + 3} width={cell - 6} height={cell - 6} rx="8" />
          <text className={styles.glyph} x={view.start.x + cell / 2} y={view.start.y + cell / 2} textAnchor="middle" dominantBaseline="central">
            ▶
          </text>
        </g>
        <g aria-label={view.goal.title}>
          <title>{view.goal.title}</title>
          <rect className={styles.goal} x={view.goal.x + 3} y={view.goal.y + 3} width={cell - 6} height={cell - 6} rx="8" />
          <text className={styles.glyph} x={view.goal.x + cell / 2} y={view.goal.y + cell / 2} textAnchor="middle" dominantBaseline="central">
            ⚑
          </text>
        </g>
        {view.bonuses.map((m) => (
          <g key={m.key} aria-label={m.title} data-collected={m.collected}>
            <title>{m.title}</title>
            <polygon
              className={styles.bonus}
              points={`${String(m.x + cell / 2)},${String(m.y + 6)} ${String(m.x + cell - 6)},${String(m.y + cell / 2)} ${String(m.x + cell / 2)},${String(m.y + cell - 6)} ${String(m.x + 6)},${String(m.y + cell / 2)}`}
            />
            <text className={styles.glyph} x={m.x + cell / 2} y={m.y + cell / 2} textAnchor="middle" dominantBaseline="central">
              {m.collected ? '✓' : '★'}
            </text>
          </g>
        ))}
        {view.path === '' ? null : <path className={styles.path} data-path="visited" d={view.path} />}
        {view.ahead === null ? null : (
          <rect className={styles.ahead} x={view.ahead.x + 2} y={view.ahead.y + 2} width={cell - 4} height={cell - 4} rx="6" />
        )}
        <g className={styles.robot} style={{ transform: `translate(${String(view.robot.x)}px, ${String(view.robot.y)}px)` }}>
          <RobotAvatar avatar={avatar} state={view.robot.state} heading={view.robot.heading} size={cell} />
        </g>
      </svg>
      <figcaption className={styles.caption} aria-live="polite" data-state={view.robot.state}>
        {ROBOT_STATES[view.robot.state]}
      </figcaption>
      <p className={styles.legend}>
        {UI_TEXTS.MAP.START} ▶ · {UI_TEXTS.MAP.GOAL} ⚑ · {UI_TEXTS.MAP.HAZARD} ! · {UI_TEXTS.MAP.BONUS} ★
        {view.zone === '' ? null : (
          <>
            {' '}
            · {UI_TEXTS.MAP.GOAL_ZONE} <span className={styles.swatch} aria-hidden="true" />
          </>
        )}
      </p>
    </figure>
  );
}
