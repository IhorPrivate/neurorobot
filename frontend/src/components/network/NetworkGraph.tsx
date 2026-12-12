import type { ReactElement } from 'react';

import { useNetworkGraph } from '@/hooks/useNetworkGraph';
import type { NetworkGraphProps } from '@/types/network';

import styles from './NetworkGraph.module.scss';

/** SVG drawing of the model: neurons, signed weights, the trace of one decision and a weight diff. */
export function NetworkGraph(props: NetworkGraphProps): ReactElement {
  const view = useNetworkGraph(props);

  if (view.invalid !== null) {
    return (
      <p className={styles.notice} role="alert">
        {view.invalid}
      </p>
    );
  }

  return (
    <div className={styles.graph}>
      {view.notice !== null && (
        <p className={styles.notice} role="note">
          {view.notice}
        </p>
      )}
      <svg
        className={styles.svg}
        viewBox={view.viewBox}
        role={view.role}
        aria-label={props.title}
        data-selectable={view.onPointerSelect ? 'true' : undefined}
        onClick={view.onPointerSelect ?? undefined}
      >
        {view.columns.map((column) => (
          <text key={column.key} className={styles.heading} x={column.x} y={column.y} textAnchor="middle">
            {column.label}
          </text>
        ))}
        {view.edges.map((edge) => (
          <g key={edge.key}>
            <line
              className={styles.edge}
              data-sign={edge.sign}
              data-pulse={edge.pulse ? 'true' : undefined}
              data-selected={edge.selected ? 'true' : undefined}
              data-changed={edge.changed ? 'true' : undefined}
              x1={edge.x1}
              y1={edge.y1}
              x2={edge.x2}
              y2={edge.y2}
              strokeWidth={edge.width}
            />
            <text
              className={styles.edgeLabel}
              data-sign={edge.sign}
              x={edge.labelX}
              y={edge.labelY}
              textAnchor="middle"
              dominantBaseline="central"
            >
              {edge.label}
            </text>
            {edge.selectable && (
              <line
                className={styles.hit}
                role="button"
                tabIndex={0}
                aria-pressed={edge.selected}
                aria-label={edge.ariaLabel}
                x1={edge.x1}
                y1={edge.y1}
                x2={edge.x2}
                y2={edge.y2}
                strokeWidth={edge.hitWidth}
                data-target={edge.target}
                onKeyDown={edge.onKeyDown}
              />
            )}
          </g>
        ))}
        {view.nodes.map((node) => (
          <g key={node.key}>
            <circle
              className={styles.node}
              data-chosen={node.chosen ? 'true' : undefined}
              data-selected={node.selected ? 'true' : undefined}
              data-changed={node.changed ? 'true' : undefined}
              data-selectable={node.selectable ? 'true' : undefined}
              cx={node.x}
              cy={node.y}
              r={node.r}
              role={node.selectable ? 'button' : undefined}
              tabIndex={node.selectable ? 0 : undefined}
              aria-pressed={node.selectable ? node.selected : undefined}
              aria-label={node.selectable ? node.ariaLabel : undefined}
              data-target={node.selectable ? node.target : undefined}
              onKeyDown={node.selectable ? node.onKeyDown : undefined}
            />
            <text className={styles.nodeLabel} x={node.labelX} y={node.labelY} textAnchor={node.labelAnchor}>
              {node.label}
            </text>
            {node.activation !== null && (
              <text className={styles.nodeValue} x={node.x} y={node.activationY} textAnchor="middle" dominantBaseline="central">
                {node.activation}
              </text>
            )}
            {node.bias !== null && (
              <text className={styles.nodeBias} x={node.x} y={node.biasY} textAnchor="middle" dominantBaseline="central">
                {node.bias}
              </text>
            )}
            {node.chosen && (
              <text className={styles.chosen} x={node.x} y={node.chosenY} textAnchor="middle">
                {node.chosenText}
              </text>
            )}
          </g>
        ))}
      </svg>
    </div>
  );
}
