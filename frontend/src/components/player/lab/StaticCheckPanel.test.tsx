import { screen, waitFor, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { describe, expect, it, vi } from 'vitest';

import { PROBLEM_TEXTS, SHELL_TEXTS } from '@/constants/playerTexts';
import { getDecisionTrace } from '@/services/modelService';
import { aModel, aPlayerSnapshot, aPlayerWorld, aProblem, renderWithPlayer } from '@/test/playerBuilders';
import { aTrace, anArchitecture, someParameters } from '@/test/uiKitBuilders';

import { StaticCheckPanel } from './StaticCheckPanel';

vi.mock('@/services/modelService');

const T = SHELL_TEXTS.STATIC_CHECK;

describe('StaticCheckPanel', () => {
  // Red when the values follow the order of the world's observations (obs0, obs2, obs3) instead of the model's keys.
  it("T47 toggling an input and \"Перевірити\" calls the trace with the values in the model's key order; the chosen action is shown", async () => {
    const user = userEvent.setup();
    const architecture = { ...anArchitecture([3, 3]), observationKeys: ['obs2', 'obs0', 'obs3'] };
    const model = aModel({ architecture, parameters: someParameters(architecture) });
    vi.mocked(getDecisionTrace).mockResolvedValue(aTrace(architecture));
    renderWithPlayer(<StaticCheckPanel />, { snapshot: aPlayerSnapshot({ currentModel: model }) });

    const sensors = screen.getAllByRole('button', { pressed: false });
    expect(sensors.map((s) => s.textContent)).toEqual(['Датчик 3вимкнений', 'Датчик 1вимкнений', 'Датчик 4вимкнений']);
    await user.click(screen.getByRole('button', { name: /Датчик 3/ }));
    expect(screen.getByRole('button', { name: /Датчик 3/ })).toHaveAttribute('aria-pressed', 'true');
    await user.click(screen.getByRole('button', { name: T.CHECK }));

    await waitFor(() => {
      expect(getDecisionTrace).toHaveBeenCalledExactlyOnceWith({ observation: [1, 0, 0] });
    });
    expect(await screen.findByText(`${T.RESULT}:`, { exact: false })).toHaveTextContent('Хід 1');
    expect(screen.getByText(T.SCORES)).toBeVisible();
    expect(screen.getByText('Хід 2: 0,00')).toBeVisible();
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

  // Red when "off" is the minimum: a signed sensor would start at -1 and a pupil who checks at once sends -1, not "no bonus".
  it('T135 a signed sensor (-1..1) sends 0 without a choice and -1 or 1 from its group; on/off sensors still flip 0 <-> 1', async () => {
    const user = userEvent.setup();
    const architecture = { ...anArchitecture([3, 3]), observationKeys: ['obs0', 'bonus_side'] };
    const model = aModel({ architecture, parameters: someParameters(architecture) });
    const base = aPlayerWorld();
    const world = {
      ...base,
      observations: [...base.observations, { key: 'bonus_side', title: 'Бонус збоку', description: '', min: -1, max: 1, base: false }],
    };
    vi.mocked(getDecisionTrace).mockResolvedValue(aTrace(architecture));
    renderWithPlayer(<StaticCheckPanel />, { snapshot: aPlayerSnapshot({ currentModel: model, world }) });
    const asked = async (): Promise<number[]> => {
      await user.click(screen.getByRole('button', { name: T.CHECK }));
      await waitFor(() => {
        expect(getDecisionTrace).toHaveBeenCalled();
      });
      const call = vi.mocked(getDecisionTrace).mock.calls.at(-1)?.[0];
      return call !== undefined && 'observation' in call ? call.observation : [];
    };

    expect(await asked()).toEqual([0, 0]);

    const group = screen.getByRole('group', { name: 'Бонус збоку' });
    await user.click(within(group).getByRole('button', { name: '−1' }));
    vi.mocked(getDecisionTrace).mockClear();
    expect(await asked()).toEqual([0, -1]);
    await user.click(within(group).getByRole('button', { name: '+1' }));
    vi.mocked(getDecisionTrace).mockClear();
    expect(await asked()).toEqual([0, 1]);

    await user.click(screen.getByRole('button', { name: /Датчик 1/ }));
    vi.mocked(getDecisionTrace).mockClear();
    expect(await asked()).toEqual([1, 1]);
    await user.click(screen.getByRole('button', { name: /Датчик 1/ }));
    vi.mocked(getDecisionTrace).mockClear();
    expect(await asked()).toEqual([0, 1]);
  });
});
