import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';

import { ARCHITECT_TEXTS as T } from '@/constants/architectTexts';
import { aStep } from '@/test/uiKitBuilders';
import { buildStepView } from '@/utils/attemptView';

import { StepDetails } from './StepDetails';

describe('StepDetails', () => {
  // Red when events are keyed by their text, so two equal events collapse or React warns about duplicate keys.
  it('T146 StepDetails: two equal events render both', () => {
    const error = vi.spyOn(console, 'error').mockImplementation(() => undefined);
    const step = buildStepView(aStep({ stepNo: 2, action: 'act0', qValues: [1, 0, 0], events: ['COLLISION', 'COLLISION'] }), ['act0', 'act1', 'act2'], (key) => key);

    render(<StepDetails step={step} />);

    expect(screen.getAllByText(T.EVENTS.COLLISION ?? 'missing')).toHaveLength(2);
    expect(error).not.toHaveBeenCalled();
  });
});
