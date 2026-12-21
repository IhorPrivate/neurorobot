import type { ReactElement } from 'react';

import type { GuideSlide, GuideVariant, GuideVisual } from '@/types/guide';

import { GuideArt } from './GuideArt';
import styles from './GuideSlideView.module.scss';
import { ScoreWidget } from './ScoreWidget';
import { SensorsWidget } from './SensorsWidget';
import { TrainingWidget } from './TrainingWidget';

/** The illustration or widget of a slide. */
function Visual({ visual }: { visual: GuideVisual }): ReactElement {
  switch (visual.kind) {
    case 'art':
      return <GuideArt art={visual.art} />;
    case 'sensors':
      return <SensorsWidget showWeights={visual.showWeights} />;
    case 'training':
      return <TrainingWidget />;
    case 'score':
      return <ScoreWidget />;
  }
}

/** One slide: title, lead, points, visual on a paper card and hint; carries the bright theme itself. */
export function GuideSlideView({ slide, variant = 'phone' }: { slide: GuideSlide; variant?: GuideVariant }): ReactElement {
  const { text, visual } = slide;
  return (
    <article
      className={styles.slide}
      data-testid="guide-slide"
      data-slide-id={slide.id}
      data-accent={slide.accent}
      data-variant={variant}
    >
      <div className={styles.column}>
        <h1 className={styles.title}>{text.TITLE}</h1>
        <p className={styles.lead}>{text.LEAD}</p>
        {text.POINTS !== undefined && text.POINTS.length > 0 && (
          <ul className={styles.points}>
            {text.POINTS.map((point) => (
              <li key={point} className={styles.point}>{point}</li>
            ))}
          </ul>
        )}
        <div className={styles.visual} data-testid="guide-visual" data-kind={visual.kind}>
          <Visual visual={visual} />
        </div>
        {text.HINT !== undefined && <p className={styles.hint}>{text.HINT}</p>}
      </div>
    </article>
  );
}
