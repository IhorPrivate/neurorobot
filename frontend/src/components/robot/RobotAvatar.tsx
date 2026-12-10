import { ROBOT_STATES } from '@/constants/uiTexts';
import type { AvatarDto, Heading } from '@/types';
import type { RobotState } from '@/types/scene';
import { headingAngle } from '@/utils/gridScene';

import styles from './RobotAvatar.module.scss';

/** Props of `RobotAvatar`. */
export interface RobotAvatarProps {
  avatar: AvatarDto;
  /** Default `IDLE`. */
  state?: RobotState;
  /** Default `E`. */
  heading?: Heading;
  /** Side in CSS px (or SVG units when nested in an SVG); default 64. */
  size?: number;
  /** Position inside the SVG of `GameMap`; default 0. */
  x?: number;
  y?: number;
  /** Name of the robot, put before the state in the accessible name. */
  title?: string;
}

/** Side of the avatar drawing, in its own viewBox units. */
const BODY = 64;
const VIEW_HEIGHT = 80;

/** Face of the robot: eyes by style. */
function Eyes({ style }: { style: AvatarDto['eyeStyle'] }) {
  switch (style) {
    case 'ROUND':
      return (
        <>
          <circle className={styles.eye} cx="24" cy="26" r="5" />
          <circle className={styles.eye} cx="40" cy="26" r="5" />
        </>
      );
    case 'OVAL':
      return (
        <>
          <ellipse className={styles.eye} cx="24" cy="26" rx="4" ry="6" />
          <ellipse className={styles.eye} cx="40" cy="26" rx="4" ry="6" />
        </>
      );
    case 'VISOR':
      return <rect className={styles.eye} x="16" y="21" width="32" height="9" rx="4" />;
    case 'PIXEL':
      return (
        <>
          <rect className={styles.eye} x="19" y="21" width="9" height="9" />
          <rect className={styles.eye} x="36" y="21" width="9" height="9" />
        </>
      );
  }
}

/** Extra detail of the body. */
function Detail({ detail }: { detail: AvatarDto['detail'] }) {
  switch (detail) {
    case 'NONE':
      return null;
    case 'ANTENNA':
      return (
        <>
          <line className={styles.stroke} x1="32" y1="10" x2="32" y2="3" />
          <circle className={styles.eye} cx="32" cy="3" r="3" />
        </>
      );
    case 'STRIPES':
      return (
        <>
          <line className={styles.stroke} x1="16" y1="42" x2="48" y2="42" />
          <line className={styles.stroke} x1="16" y1="48" x2="48" y2="48" />
        </>
      );
    case 'BOLTS':
      return (
        <>
          <circle className={styles.eye} cx="14" cy="50" r="2.5" />
          <circle className={styles.eye} cx="50" cy="50" r="2.5" />
        </>
      );
  }
}

/** Robot drawn from an avatar; faces `heading`, shows the state as text (and as motion where allowed). */
export function RobotAvatar({ avatar, state = 'IDLE', heading = 'E', size = BODY, x = 0, y = 0, title }: RobotAvatarProps) {
  const label = ROBOT_STATES[state];
  const name = title === undefined ? label : `${title}: ${label}`;
  return (
    <svg
      className={styles.root}
      x={x}
      y={y}
      width={size}
      height={(size * VIEW_HEIGHT) / BODY}
      viewBox={`0 0 ${String(BODY)} ${String(VIEW_HEIGHT)}`}
      role="img"
      aria-label={name}
      data-body={avatar.bodyColor}
      data-state={state}
    >
      <title>{name}</title>
      <g className={styles.motion}>
        <g transform={`rotate(${String(headingAngle(heading))} 32 32)`}>
          <rect className={styles.body} x="8" y="10" width="48" height="44" rx="10" />
          <polygon className={styles.nose} points="26,10 38,10 32,3" />
          <Eyes style={avatar.eyeStyle} />
          <Detail detail={avatar.detail} />
        </g>
      </g>
      <text className={styles.label} data-role="state-label" x="32" y="73" textAnchor="middle">
        {label}
      </text>
    </svg>
  );
}
