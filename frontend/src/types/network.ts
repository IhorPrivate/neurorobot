import type {
  DecisionTraceResponse,
  ModelArchitecture,
  ModelDiffResponse,
  ModelParameters,
} from '@/types';

/** One weight: `layer` is the index into `parameters.weights`. */
export interface EdgeRef {
  layer: number;
  from: number;
  to: number;
}

/** One neuron: `layer` is the index into `architecture.layers` (>= 1 for a bias); `BiasChangeDto.layer` = layer - 1. */
export interface NeuronRef {
  layer: number;
  index: number;
}

/** What the player edits: a weight or a bias. */
export type WeightTarget = { kind: 'weight'; edge: EdgeRef } | { kind: 'bias'; neuron: NeuronRef };

/** Drawing area of the graph in CSS pixels. */
export interface GraphSize {
  width: number;
  height: number;
}

/** `why` shows the strongest contributions of one decision, `full` the whole network. */
export type NetworkView = 'why' | 'full';

/** Sign class of a weight; `neutral` when it rounds to 0,0. */
export type WeightSign = 'positive' | 'negative' | 'neutral';

/** One neuron of the drawing. */
export interface LayoutNode {
  layer: number;
  index: number;
  x: number;
  y: number;
  label: string;
}

/** One connection of the drawing; `layer` is the index into `parameters.weights`. */
export interface LayoutEdge {
  layer: number;
  from: number;
  to: number;
  x1: number;
  y1: number;
  x2: number;
  y2: number;
}

/** Positions of every neuron and connection. */
export interface NetworkLayout {
  nodes: LayoutNode[];
  edges: LayoutEdge[];
}

/** Props of `NetworkGraph`. */
export interface NetworkGraphProps {
  architecture: ModelArchitecture;
  parameters: ModelParameters;
  /** Accessible name of the drawing. */
  title: string;
  trace?: DecisionTraceResponse | null;
  view?: NetworkView;
  diff?: ModelDiffResponse | null;
  selected?: WeightTarget | null;
  /** Absent: the graph is read-only and nothing in it is a button. */
  onSelect?: (target: WeightTarget) => void;
  /** Pulse the edges of the trace (CSS only, reduced motion respected). */
  pulse?: boolean;
  /**
   * ViewBox size, default 360 x 280. The drawing scales to its container: pass the rendered width
   * (or keep the container at least this wide), or the 44-unit hit bands and 22-unit node radius
   * fall below 44 CSS px.
   */
  size?: GraphSize;
}

/** Props of `WeightEditor` (content of a bottom sheet). */
export interface WeightEditorProps {
  architecture: ModelArchitecture;
  target: WeightTarget;
  savedValue: number;
  value: number;
  /** `WorldViewDto.weightStep`. */
  step: number;
  trace?: DecisionTraceResponse | null;
  dirty: boolean;
  pending?: boolean;
  /** Set: the slider and Save are disabled and the reason is shown. */
  disabledReason?: string | null;
  error?: string | null;
  onChange: (value: number) => void;
  onCommit: () => void;
  onDiscard: () => void;
}

/** Version counters of the fetched REST state that the event rules start from. */
export interface SyncCounters {
  sessionVersion: number;
  /** Participant state version of the fetched state; null for the admin and the screen role. */
  stateVersion: number | null;
  leaderboardVersion: number | null;
}

/** State of the socket as the interface shows it (re-exported by `services/realtimeClient`). */
export type ConnectionStatus = 'idle' | 'connecting' | 'online' | 'reconnecting' | 'offline';

/** Props of `ConnectionBanner`. */
export interface ConnectionBannerProps {
  status: ConnectionStatus;
  /** A REST snapshot is being fetched. */
  syncing: boolean;
  /** Offered as a button while the connection is lost. */
  onRetry?: () => void;
}
