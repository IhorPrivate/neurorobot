import type { ReactElement } from 'react';

import { RobotAvatar } from '@/components/robot/RobotAvatar';
import { GUIDE_ATTEMPTS_DEMO, GUIDE_JOIN_CODE_DEMO, GUIDE_ROBOT_AVATAR } from '@/constants/guide';
import { GUIDE_TEXTS } from '@/constants/guideTexts';
import { STRATEGY_NAMES } from '@/constants/trainerTexts';
import { UI_TEXTS } from '@/constants/uiTexts';
import type { GuideArtId } from '@/types/guide';
import { formatScore } from '@/utils/scoreFormat';

import styles from './GuideArt.module.scss';

// Static geometry of the drawings, in viewBox units (0 0 240 180).
const ROW3 = [50, 90, 130] as const;
/** The game's four base sensors in the `layers` drawing. */
const LAYER_IN = [36, 68, 100, 132] as const;
const LOOP_ARCS = [
  { id: 'a', tone: 'sun', d: 'M132.6 44.5A52 52 0 0 1 170.5 82.4', head: '172.4,90.2 175.8,79 164.1,81.9', x: 190, y: 36 },
  { id: 'b', tone: 'mint', d: 'M170.5 107.6A52 52 0 0 1 132.6 145.5', head: '124.8,147.4 136,150.8 133.1,139.1', x: 190, y: 166 },
  { id: 'c', tone: 'sky', d: 'M107.4 145.5A52 52 0 0 1 69.5 107.6', head: '67.6,99.8 64.2,111 75.9,108.1', x: 50, y: 166 },
  { id: 'd', tone: 'coral', d: 'M69.5 82.4A52 52 0 0 1 107.4 44.5', head: '115.2,42.6 104,39.2 106.9,50.9', x: 50, y: 36 },
] as const;
const QR = [
  [1, 1, 1, 0, 1, 1, 1],
  [1, 0, 1, 0, 1, 0, 1],
  [1, 1, 1, 0, 1, 1, 1],
  [0, 0, 0, 1, 0, 0, 0],
  [1, 1, 0, 1, 0, 1, 1],
  [0, 1, 1, 0, 1, 1, 0],
  [1, 0, 1, 1, 1, 0, 1],
] as const;
const MAP_CELLS = [0, 1, 2, 3, 4] as const;
const MAP_WALLS = [
  { id: 'w1', c: 1, r: 1 },
  { id: 'w2', c: 2, r: 1 },
  { id: 'w3', c: 1, r: 3 },
] as const;
const ARCH = [
  { id: 'a0', x: 8, hidden: [] as readonly number[], label: '0' },
  { id: 'a2', x: 84, hidden: [75, 105], label: '2' },
  { id: 'a3', x: 160, hidden: [60, 90, 120], label: '3' },
] as const;
const ARCH_IN = [54, 78, 102, 126] as const;
const ARCH_OUT = [60, 90, 120] as const;
/** Line height of a table name on the podium drawing (its font is `--guide-svg-small`, 11 units). */
const PODIUM_LINE = 12;

/** Robot on a strip of cells, a dotted route to the finish flag. */
function RobotArt(): ReactElement {
  return (
    <>
      {[0, 1, 2, 3, 4].map((i) => (
        <rect key={i} className={i === 4 ? styles.mint : styles.paperCell} x={10 + 44 * i} y="122" width="40" height="40" rx="6" />
      ))}
      <path className={styles.route} d="M54 142H186" />
      <path className={styles.inkLine} d="M196 96v52" />
      <path className={styles.coral} d="M196 96l26 9-26 9z" />
      <circle className={styles.sun} cx="200" cy="40" r="14" />
      <RobotAvatar avatar={GUIDE_ROBOT_AVATAR} state="MOVING" x={0} y={46} size={60} />
    </>
  );
}

/** Phone with a QR square and a lesson code. */
function JoinArt(): ReactElement {
  return (
    <>
      <circle className={styles.sun} cx="44" cy="54" r="22" />
      <circle className={styles.violet} cx="200" cy="130" r="18" />
      <rect className={styles.ink} x="80" y="8" width="80" height="164" rx="14" />
      <rect className={styles.paper} x="88" y="24" width="64" height="124" rx="6" />
      <g transform="translate(99 34)">
        {QR.map((row, r) =>
          row.map((bit, c) =>
            bit === 1 ? <rect key={`${String(r)}-${String(c)}`} className={styles.ink} x={c * 6} y={r * 6} width="6" height="6" /> : null,
          ),
        )}
      </g>
      <rect className={styles.sun} x="88" y="88" width="64" height="22" rx="5" />
      <text className={styles.code} x="120" y="104" textAnchor="middle">
        {GUIDE_JOIN_CODE_DEMO}
      </text>
      <rect className={styles.mint} x="94" y="118" width="52" height="20" rx="10" />
      <circle className={styles.ink} cx="120" cy="160" r="4" />
    </>
  );
}

/** Four arrows in a ring, one word of the game cycle by each. */
function LoopArt(): ReactElement {
  return (
    <>
      {LOOP_ARCS.map((arc, i) => (
        <g key={arc.id}>
          <path className={styles.arc} data-tone={arc.tone} d={arc.d} />
          <polygon className={styles.ink} points={arc.head} />
          <text className={styles.word} x={arc.x} y={arc.y} textAnchor="middle">
            {GUIDE_TEXTS.ART_WORDS.LOOP[i]}
          </text>
        </g>
      ))}
      <circle className={styles.mint} cx="120" cy="95" r="24" />
      <polygon className={styles.ink} points="112,82 112,108 134,95" />
    </>
  );
}

/** Four sensors (the game's base set), a hidden layer and three actions: columns of neurons. */
function LayersArt(): ReactElement {
  return (
    <>
      {LAYER_IN.map((from, i) =>
        ROW3.map((to, j) => (
          <line key={`${String(from)}-${String(to)}`} className={i === j ? styles.edgePlus : styles.edge} x1="40" y1={from} x2="120" y2={to} />
        )),
      )}
      {ROW3.map((from, i) =>
        ROW3.map((to, j) => (
          <line key={`${String(from)}-${String(to)}`} className={i + j === 2 ? styles.edgeMinus : styles.edge} x1="120" y1={from} x2="200" y2={to} />
        )),
      )}
      {LAYER_IN.map((y) => (
        <circle key={y} className={styles.neuron} data-tone="sky" cx="40" cy={y} r="12" />
      ))}
      {ROW3.map((y) => (
        <g key={y}>
          <circle className={styles.neuron} data-tone="violet" cx="120" cy={y} r="13" />
          <circle className={styles.neuron} data-tone="mint" cx="200" cy={y} r="13" />
        </g>
      ))}
      <text className={styles.small} x="40" y="170" textAnchor="middle">
        {GUIDE_TEXTS.ART_WORDS.LAYERS[0]}
      </text>
      <text className={styles.small} x="120" y="26" textAnchor="middle">
        {GUIDE_TEXTS.ART_WORDS.LAYERS[1]}
      </text>
      <text className={styles.small} x="200" y="170" textAnchor="middle">
        {GUIDE_TEXTS.ART_WORDS.LAYERS[2]}
      </text>
    </>
  );
}

/** Three small networks of four sensors and three actions, with 0, 2 and 3 hidden neurons. */
function ArchitecturesArt(): ReactElement {
  return (
    <>
      {ARCH.map((net) => (
        <g key={net.id}>
          <rect className={styles.paperCell} x={net.x} y="40" width="72" height="100" rx="10" />
          {net.hidden.length === 0
            ? ARCH_IN.map((from) =>
                ARCH_OUT.map((to) => (
                  <line key={`${String(from)}-${String(to)}`} className={styles.edge} x1={net.x + 12} y1={from} x2={net.x + 60} y2={to} />
                )),
              )
            : net.hidden.map((h) => (
                <g key={h}>
                  {ARCH_IN.map((from) => (
                    <line key={from} className={styles.edge} x1={net.x + 12} y1={from} x2={net.x + 36} y2={h} />
                  ))}
                  {ARCH_OUT.map((to) => (
                    <line key={to} className={styles.edge} x1={net.x + 36} y1={h} x2={net.x + 60} y2={to} />
                  ))}
                </g>
              ))}
          {ARCH_IN.map((y) => (
            <circle key={y} className={styles.neuron} data-tone="sky" cx={net.x + 12} cy={y} r="6" />
          ))}
          {ARCH_OUT.map((y) => (
            <circle key={y} className={styles.neuron} data-tone="mint" cx={net.x + 60} cy={y} r="7" />
          ))}
          {net.hidden.map((h) => (
            <circle key={h} className={styles.neuron} data-tone="violet" cx={net.x + 36} cy={h} r="8" />
          ))}
          <circle className={styles.neuron} data-tone="sun" cx={net.x + 36} cy="160" r="14" />
          <text className={styles.word} x={net.x + 36} y="165" textAnchor="middle">
            {net.label}
          </text>
        </g>
      ))}
    </>
  );
}

/** 5x5 map: start, finish flag, walls, a danger zone, a bonus and the dotted route. */
function MapArt(): ReactElement {
  return (
    <>
      {MAP_CELLS.map((r) =>
        MAP_CELLS.map((c) => (
          <rect key={`${String(r)}-${String(c)}`} className={styles.paperCell} x={45 + 30 * c} y={15 + 30 * r} width="30" height="30" />
        )),
      )}
      {MAP_WALLS.map((wall) => (
        <rect key={wall.id} className={styles.ink} x={45 + 30 * wall.c} y={15 + 30 * wall.r} width="30" height="30" />
      ))}
      <rect className={styles.hatch} data-tone="coral" x="135" y="105" width="30" height="30" />
      <path className={styles.hatchLines} d="M135 115l10-10M135 125l20-20M135 135l30-30M145 135l20-20M155 135l10-10" />
      <rect className={styles.mint} x="45" y="135" width="30" height="30" />
      <rect className={styles.sky} x="165" y="15" width="30" height="30" />
      <polygon className={styles.sunStar} points="120,80 124,88 133,89 126,95 128,104 120,99 112,104 114,95 107,89 116,88" />
      <path className={styles.route} d="M60 150V90H150V30H176" />
      <path className={styles.inkLine} d="M178 42V20" />
      <path className={styles.coral} d="M178 20l12 4-12 4z" />
      <text className={styles.small} x="60" y="176" textAnchor="middle">
        {UI_TEXTS.MAP.START}
      </text>
      <text className={styles.small} x="180" y="13" textAnchor="middle">
        {UI_TEXTS.MAP.GOAL}
      </text>
    </>
  );
}

/** Compass, shield and star with the names of the three strategies. */
function StrategiesArt(): ReactElement {
  return (
    <>
      <g>
        <g transform="translate(-6 0)">
          <circle className={styles.badge} data-tone="sky" cx="36" cy="34" r="24" />
          <polygon className={styles.coral} points="36,16 42,34 36,52 30,34" />
          <polygon className={styles.ink} points="36,34 42,34 36,52 30,34" />
        </g>
        <text className={styles.word} x="62" y="39">
          {STRATEGY_NAMES.EXPLORER}
        </text>
      </g>
      <g>
        <g transform="translate(-6 0)">
          <circle className={styles.badge} data-tone="mint" cx="36" cy="92" r="24" />
          <path className={styles.ink} d="M36 74l14 5v10c0 9-6 15-14 19-8-4-14-10-14-19V79z" />
          <path className={styles.mint} d="M36 80l9 3v6c0 6-4 10-9 13z" />
        </g>
        <text className={styles.word} x="62" y="97">
          {STRATEGY_NAMES.CAUTIOUS}
        </text>
      </g>
      <g>
        <g transform="translate(-6 0)">
          <circle className={styles.badge} data-tone="sun" cx="36" cy="150" r="24" />
          <polygon className={styles.ink} points="36,134 41,144 52,145 44,152 46,163 36,157 26,163 28,152 20,145 31,144" />
        </g>
        <text className={styles.word} x="62" y="155">
          {STRATEGY_NAMES.REWARD_SEEKER}
        </text>
      </g>
    </>
  );
}

/** Three podium steps and the names of the three ranking tables. */
function PodiumArt(): ReactElement {
  const tables = [
    { id: 'overall', y: 34, tone: 'sun', name: UI_TEXTS.BOARD.OVERALL },
    { id: 'quality', y: 90, tone: 'sky', name: UI_TEXTS.BOARD.QUALITY },
    { id: 'speed', y: 146, tone: 'violet', name: UI_TEXTS.BOARD.SPEED },
  ] as const;
  return (
    <>
      <rect className={styles.step} data-tone="sky" x="6" y="104" width="34" height="62" rx="4" />
      <rect className={styles.step} data-tone="sun" x="40" y="74" width="34" height="92" rx="4" />
      <rect className={styles.step} data-tone="violet" x="74" y="124" width="34" height="42" rx="4" />
      <text className={styles.word} x="23" y="130" textAnchor="middle">2</text>
      <text className={styles.word} x="57" y="100" textAnchor="middle">1</text>
      <text className={styles.word} x="91" y="148" textAnchor="middle">3</text>
      <polygon className={styles.sunStar} points="57,40 61,49 70,50 63,56 65,65 57,60 49,65 51,56 44,50 53,49" />
      {tables.map((table) => (
        <g key={table.id}>
          <rect className={styles.paperCell} x="118" y={table.y - 18} width="22" height="28" rx="3" />
          <rect className={styles.tab} data-tone={table.tone} x="118" y={table.y - 18} width="22" height="8" rx="3" />
          <path className={styles.edge} d={`M122 ${String(table.y - 4)}h14M122 ${String(table.y + 2)}h14`} />
          {/* one word a line, centred on the sheet: «Загальний рейтинг» on one line leaves the viewBox (94 units from x 146) */}
          <text className={styles.tiny} x="146" y={table.y}>
            {table.name.split(' ').map((word, line, words) => (
              <tspan key={word} x="146" y={table.y + (line - (words.length - 1) / 2) * PODIUM_LINE}>
                {word}
              </tspan>
            ))}
          </text>
        </g>
      ))}
    </>
  );
}

/** Three scored runs; the best one wears a crown. */
function AttemptsArt(): ReactElement {
  const runs = [
    { id: 'r1', x: 42, r: 30, best: false, score: GUIDE_ATTEMPTS_DEMO[0] },
    { id: 'r2', x: 120, r: 38, best: true, score: GUIDE_ATTEMPTS_DEMO[1] },
    { id: 'r3', x: 198, r: 30, best: false, score: GUIDE_ATTEMPTS_DEMO[2] },
  ] as const;
  return (
    <>
      {runs.map((run, i) => (
        <g key={run.id}>
          <circle className={styles.badge} data-tone={run.best ? 'sun' : 'paper'} cx={run.x} cy="110" r={run.r} />
          <text className={styles.word} x={run.x} y="115" textAnchor="middle">
            {formatScore(run.score)}
          </text>
          <text className={styles.tiny} x={run.x} y={run.best ? 176 : 162} textAnchor="middle">
            {GUIDE_TEXTS.ART_WORDS.ATTEMPT(i + 1)}
          </text>
        </g>
      ))}
      <polygon className={styles.badge} data-tone="sun" points="98,62 104,40 114,56 120,34 126,56 136,40 142,62" />
    </>
  );
}

/** One of the nine inline illustrations of the guide; colours come from the theme, nothing is loaded. */
export function GuideArt({ art }: { art: GuideArtId }): ReactElement {
  return (
    <svg className={styles.art} viewBox="0 0 240 180" role="img" aria-label={GUIDE_TEXTS.ART[art]} data-art={art}>
      {art === 'robot' && <RobotArt />}
      {art === 'join' && <JoinArt />}
      {art === 'loop' && <LoopArt />}
      {art === 'layers' && <LayersArt />}
      {art === 'architectures' && <ArchitecturesArt />}
      {art === 'map' && <MapArt />}
      {art === 'strategies' && <StrategiesArt />}
      {art === 'podium' && <PodiumArt />}
      {art === 'attempts' && <AttemptsArt />}
    </svg>
  );
}
