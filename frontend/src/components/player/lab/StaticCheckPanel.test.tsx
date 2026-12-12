import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { SHELL_TEXTS } from '@/constants/playerTexts';
import { getDecisionTrace } from '@/services/modelService';
import { aModel, aPlayerSnapshot, renderWithPlayer } from '@/test/playerBuilders';
import { aTrace, anArchitecture, someParameters } from '@/test/uiKitBuilders';

import { StaticCheckPanel } from './StaticCheckPanel';

vi.mock('@/services/modelService');

const T = SHELL_TEXTS.STATIC_CHECK;

describe('StaticCheckPanel', () => {
  // Red when the values follow the order of the world's observations (obs0, obs2, obs3) instead of the model's keys.
  it("T47 toggling an input and \"Проверить\" calls the trace with the values in the model's key order; the chosen action is shown", async () => {
    const user = userEvent.setup();
    const architecture = { ...anArchitecture([3, 3]), observationKeys: ['obs2', 'obs0', 'obs3'] };
    const model = aModel({ architecture, parameters: someParameters(architecture) });
    vi.mocked(getDecisionTrace).mockResolvedValue(aTrace(architecture));
    renderWithPlayer(<StaticCheckPanel />, { snapshot: aPlayerSnapshot({ currentModel: model }) });

    const sensors = screen.getAllByRole('button', { pressed: false });
    expect(sensors.map((s) => s.textContent)).toEqual(['Датчик 3выключен', 'Датчик 1выключен', 'Датчик 4выключен']);
    await user.click(screen.getByRole('button', { name: /Датчик 3/ }));
    expect(screen.getByRole('button', { name: /Датчик 3/ })).toHaveAttribute('aria-pressed', 'true');
    await user.click(screen.getByRole('button', { name: T.CHECK }));

    await waitFor(() => {
      expect(getDecisionTrace).toHaveBeenCalledExactlyOnceWith({ observation: [1, 0, 0] });
    });
    expect(await screen.findByText(`${T.RESULT}:`, { exact: false })).toHaveTextContent('Ход 1');
    expect(screen.getByText(T.SCORES)).toBeVisible();
    expect(screen.getByText('Ход 2: 0.00')).toBeVisible();

    // changing a sensor clears the result: it no longer describes the input
    await user.click(screen.getByRole('button', { name: /Датчик 1/ }));
    expect(screen.queryByText(T.SCORES)).not.toBeInTheDocument();
  });
});
