import { type ReactElement, useId } from 'react';

import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { AVATAR_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import type { AvatarChoices } from '@/hooks/useJoinPage';
import type { AvatarDto } from '@/types';

import styles from './RobotCustomizer.module.scss';

/** Props of `RobotCustomizer`. */
export interface RobotCustomizerProps {
  avatar: AvatarDto;
  choices: AvatarChoices;
  robotName: string;
  onChange: (patch: Partial<AvatarDto>) => void;
}

interface GroupProps<K extends keyof AvatarDto> {
  legend: string;
  field: K;
  values: ReadonlyArray<AvatarDto[K]>;
  selected: AvatarDto[K];
  names: Record<AvatarDto[K], string>;
  onChange: (patch: Partial<AvatarDto>) => void;
}

/** One radio group of the customizer. */
function Group<K extends keyof AvatarDto>({ legend, field, values, selected, names, onChange }: GroupProps<K>): ReactElement {
  const name = useId();
  return (
    <fieldset className={styles.group}>
      <legend className={styles.legend}>{legend}</legend>
      <div className={styles.options}>
        {values.map((value) => (
          <label key={value} className={styles.option}>
            <input
              className={styles.input}
              type="radio"
              name={name}
              value={value}
              checked={value === selected}
              onChange={() => {
                onChange({ [field]: value });
              }}
            />
            <span className={styles.pill}>{names[value]}</span>
          </label>
        ))}
      </div>
    </fieldset>
  );
}

/** Radio groups for body colour, eyes and detail, with a live preview of the robot. */
export function RobotCustomizer({ avatar, choices, robotName, onChange }: RobotCustomizerProps): ReactElement {
  return (
    <div className={styles.customizer}>
      <div className={styles.preview} aria-label={SHELL_TEXTS.JOIN.ROBOT_PREVIEW} role="group">
        <RobotAvatar avatar={avatar} size={96} {...(robotName.trim() === '' ? {} : { title: robotName.trim() })} />
      </div>
      <Group legend={SHELL_TEXTS.JOIN.BODY_COLOR} field="bodyColor" values={choices.bodyColor} selected={avatar.bodyColor} names={AVATAR_TEXTS.bodyColor} onChange={onChange} />
      <Group legend={SHELL_TEXTS.JOIN.EYES} field="eyeStyle" values={choices.eyeStyle} selected={avatar.eyeStyle} names={AVATAR_TEXTS.eyeStyle} onChange={onChange} />
      <Group legend={SHELL_TEXTS.JOIN.DETAIL} field="detail" values={choices.detail} selected={avatar.detail} names={AVATAR_TEXTS.detail} onChange={onChange} />
    </div>
  );
}
