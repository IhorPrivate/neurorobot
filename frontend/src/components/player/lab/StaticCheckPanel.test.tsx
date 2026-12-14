import { screen, waitFor } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { getDecisionTrace } from '@/services/modelService';
import { aModel, aPlayerSnapshot, aProblem, renderWithPlayer } from '@/test/playerBuilders';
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
  });

  // Red when a failed check shows nothing: the button would seem dead.
  it('T103 a failed check shows the failure text (network) or the problem text; pressing a sensor twice turns it off; a sensor the world does not know is not offered', async () => {
    const user = userEvent.setup();
    const architecture = { ...anArchitecture([3, 3]), observationKeys: ['obs0', 'obs1', 'unknown-key'] };
    const model = aModel({ architecture, parameters: someParameters(architecture) });
    renderWithPlayer(<StaticCheckPanel />, { snapshot: aPlayerSnapshot({ currentModel: model }) });

    expect(screen.getAllByRole('button', { pressed: false })).toHaveLength(2);
    await user.click(screen.getByRole('button', { name: /Датчик 1/ }));
    await user.click(screen.getByRole('button', { name: /Датчик 1/ }));
    expect(screen.getByRole('button', { name: /Датчик 1/ })).toHaveAttribute('aria-pressed', 'false');

    vi.mocked(getDecisionTrace).mockRejectedValueOnce(new Error('Network Error'));
    await user.click(screen.getByRole('button', { name: T.CHECK }));
    expect(await screen.findByRole('alert')).toHaveTextContent(T.FAILED);
    expect(getDecisionTrace).toHaveBeenCalledWith({ observation: [0, 0] });

    vi.mocked(getDecisionTrace).mockRejectedValueOnce(aProblem(422, 'OBSERVATION_OUT_OF_RANGE'));
    await user.click(screen.getByRole('button', { name: /Датчик 2/ }));
    await user.click(screen.getByRole('button', { name: T.CHECK }));
    await waitFor(() => {
      expect(screen.getByRole('alert')).toHaveTextContent(PROBLEM_TEXTS.OBSERVATION_OUT_OF_RANGE);
    });
  });

  // Red when the trace stays after a sensor changes: the pupil would read a decision for another input.
  it('T109 toggling a sensor after a check clears the result', async () => {
    const user = userEvent.setup();
    const architecture = anArchitecture([4, 3]);
    vi.mocked(getDecisionTrace).mockResolvedValue(aTrace(architecture));
    renderWithPlayer(<StaticCheckPanel />, { snapshot: aPlayerSnapshot() });
    await user.click(screen.getByRole('button', { name: T.CHECK }));
    expect(await screen.findByText(T.SCORES)).toBeVisible();

    await user.click(screen.getByRole('button', { name: /Датчик 1/ }));

    expect(screen.queryByText(T.SCORES)).not.toBeInTheDocument();
  });
});
