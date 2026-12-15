import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';

import { UI_TEXTS } from '@/constants/uiTexts';

import { QrCode } from './QrCode';

describe('QrCode', () => {
  // Red when the code is not an image with a name, or draws no modules.
  it('T60c QrCode is an img with its label, draws modules and the hint; a value that does not fit draws only the hint', () => {
    const ok = render(<QrCode value="https://x/player/join?code=ABC234" label="Код входа" size={200} />);
    const image = screen.getByRole('img', { name: 'Код входа' });
    expect(image).toHaveAttribute('width', '200');
    expect(ok.container.querySelector('path')?.getAttribute('d')?.length).toBeGreaterThan(50);
    expect(screen.getByText(UI_TEXTS.BOARD.QR_HINT)).toBeInTheDocument();
    ok.unmount();

    render(<QrCode value={'x'.repeat(5000)} label="Код входа" />);
    expect(screen.queryByRole('img')).not.toBeInTheDocument();
    expect(screen.getByText(UI_TEXTS.BOARD.QR_HINT)).toBeInTheDocument();
  });
});
