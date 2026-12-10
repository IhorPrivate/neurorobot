/** Distance between the chart area and its frame, in SVG units. */
export const CHART_PADDING = 8;

/** Size of a chart in SVG units. */
export interface ChartSize {
  width: number;
  height: number;
}

/** Value range mapped to the full height of the chart. */
export interface ChartDomain {
  min: number;
  max: number;
}

const round = (v: number): string => String(Math.round(v * 10) / 10);

/**
 * Scales a series to an SVG polyline: x evenly spaced, y by value (larger is higher).
 *
 * @param points - the series
 * @param size - chart size in SVG units
 * @param pick - the value of one point
 * @param domain - value range; defaults to the min and max of the series
 * @returns the `points` attribute; empty for an empty series; one point is centred
 */
export function scalePoints<T>(
  points: readonly T[],
  size: ChartSize,
  pick: (point: T) => number,
  domain?: ChartDomain,
): string {
  if (points.length === 0) return '';
  const values = points.map(pick);
  const min = domain?.min ?? Math.min(...values);
  const max = domain?.max ?? Math.max(...values);
  const innerWidth = size.width - 2 * CHART_PADDING;
  const innerHeight = size.height - 2 * CHART_PADDING;
  return values
    .map((value, i) => {
      const x = points.length === 1 ? size.width / 2 : CHART_PADDING + (i * innerWidth) / (points.length - 1);
      const ratio = max === min ? 0.5 : (Math.min(Math.max(value, min), max) - min) / (max - min);
      return `${round(x)},${round(CHART_PADDING + (1 - ratio) * innerHeight)}`;
    })
    .join(' ');
}
