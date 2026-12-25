import { act, render, renderHook, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { type PointerEvent, type ReactNode, useLayoutEffect, useRef } from 'react';
import { MemoryRouter, useLocation, useNavigate, useNavigationType } from 'react-router';
import { afterEach, describe, expect, it } from 'vitest';

import { ROUTES } from '@/constants/routes';

import { useDeckNavigation } from './useDeckNavigation';

const COUNT = 6;
const FROM = '/player/join?code=ABC234';

type Entry = string | { pathname: string; search?: string; hash?: string; state?: unknown };

function wrapperAt(entries: readonly Entry[], initialIndex?: number) {
  return function Wrapper({ children }: { children: ReactNode }) {
    return (
      <MemoryRouter initialEntries={[...entries]} initialIndex={initialIndex ?? entries.length - 1}>
        {children}
      </MemoryRouter>
    );
  };
}

/** The hook with the router facts a test reads. */
function useProbe(count: number, fallback?: string) {
  const nav = useDeckNavigation(count, fallback);
  return { nav, location: useLocation(), type: useNavigationType(), navigate: useNavigate() };
}

function renderNav(entries: readonly Entry[], fallback?: string, initialIndex?: number) {
  return renderHook(() => useProbe(COUNT, fallback), { wrapper: wrapperAt(entries, initialIndex) });
}

/** A pointer event double with the two coordinates the hook reads. */
function pointer(x: number, y: number, target: Element | null = null): PointerEvent<HTMLElement> {
  return { clientX: x, clientY: y, target } as unknown as PointerEvent<HTMLElement>;
}

describe('useDeckNavigation', () => {
  afterEach(() => {
    document.body.replaceChildren();
  });

  // Red when the replace is a push, or `state` is not passed on: the back button would step through slides, the way back would be lost.
  it('D07 /guide#3 gives index 2; onIndexChange(4) sets #5 with replace, keeps ?lang=en and state; clamps; same index goes nowhere; exitTo from state.from', () => {
    const state = { from: FROM };
    const { result } = renderNav(['/start', { pathname: '/guide', search: '?lang=en', hash: '#3', state }]);
    expect(result.current.nav.index).toBe(2);
    expect(result.current.nav.exitTo).toBe(FROM);

    act(() => {
      result.current.nav.onIndexChange(4);
    });

    expect(result.current.nav.index).toBe(4);
    expect(result.current.location).toMatchObject({ pathname: '/guide', search: '?lang=en', hash: '#5', state });
    expect(result.current.type).toBe('REPLACE');

    act(() => {
      result.current.nav.onIndexChange(-1);
    });
    expect(result.current.location.hash).toBe('#1');
    act(() => {
      result.current.nav.onIndexChange(99);
    });
    expect(result.current.location.hash).toBe('#6');

    const key = result.current.location.key;
    act(() => {
      result.current.nav.onIndexChange(5);
    });
    expect(result.current.location.key).toBe(key);

    act(() => {
      void result.current.navigate(-1);
    });
    expect(result.current.location.pathname).toBe('/start');
  });

  it('D07 exitTo is the fallback without state.from, the given fallback when there is one', () => {
    expect(renderNav(['/guide#1']).result.current.nav.exitTo).toBe(ROUTES.ROOT);
    expect(renderNav(['/guide#1'], '/player/join').result.current.nav.exitTo).toBe('/player/join');
    expect(renderNav([{ pathname: '/guide', state: { from: 'https://x.example' } }], '/admin').result.current.nav.exitTo).toBe('/admin');
  });

  // Red when the `input` guard is removed (typing in a field turns slides) or when the listener is never removed.
  it('D08 keys on window: next, previous, Home, End; nothing with Ctrl; nothing from an input; Space on a button is left to it; gone after unmount', async () => {
    const user = userEvent.setup();
    const { result } = renderNav(['/guide#3']);

    await user.keyboard('{ArrowRight}');
    expect(result.current.location.hash).toBe('#4');
    await user.keyboard('{PageDown}');
    expect(result.current.location.hash).toBe('#5');
    await user.keyboard('{ArrowLeft}');
    expect(result.current.location.hash).toBe('#4');
    await user.keyboard('{Home}');
    expect(result.current.location.hash).toBe('#1');
    await user.keyboard('{End}');
    expect(result.current.location.hash).toBe('#6');
    await user.keyboard('{Home}');
    await user.keyboard(' ');
    expect(result.current.location.hash).toBe('#2');

    act(() => {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight' }));
    });
    expect(result.current.location.hash).toBe('#3');
    await user.keyboard('{ArrowLeft}');

    await user.keyboard('{Control>}{ArrowRight}{/Control}');
    expect(result.current.location.hash).toBe('#2');

    const input = document.body.appendChild(document.createElement('input'));
    await user.click(input);
    await user.keyboard('{ArrowRight}');
    expect(result.current.location.hash).toBe('#2');
    input.remove();

    const button = document.body.appendChild(document.createElement('button'));
    await user.click(button);
    await user.keyboard(' ');
    expect(result.current.location.hash).toBe('#2');
    await user.keyboard('{ArrowRight}');
    expect(result.current.location.hash).toBe('#3');
  });

  it('D08 the listener is gone after unmount', async () => {
    const user = userEvent.setup();
    function Deck() {
      useDeckNavigation(COUNT);
      return null;
    }
    function Where() {
      return <p data-testid="hash">{useLocation().hash}</p>;
    }
    function App({ shown }: { shown: boolean }) {
      return (
        <MemoryRouter initialEntries={['/guide#3']}>
          {shown && <Deck />}
          <Where />
        </MemoryRouter>
      );
    }
    const { rerender } = render(<App shown />);
    await user.keyboard('{ArrowRight}');
    expect(screen.getByTestId('hash')).toHaveTextContent('#4');

    rerender(<App shown={false} />);
    await user.keyboard('{ArrowRight}');

    expect(screen.getByTestId('hash')).toHaveTextContent('#4');
  });

  // Red when the directions are swapped: a swipe to the left would go back.
  it('D09 gestures: down (300, 200) up (100, 210) is next; the reverse is previous; (300, 200) to (290, 400) nothing; a cancel between nothing', () => {
    const { result } = renderNav(['/guide#3']);
    const swipe = (from: readonly [number, number], to: readonly [number, number]): void => {
      act(() => {
        result.current.nav.gestures.onPointerDown(pointer(...from));
      });
      act(() => {
        result.current.nav.gestures.onPointerUp(pointer(...to));
      });
    };

    swipe([300, 200], [100, 210]);
    expect(result.current.location.hash).toBe('#4');
    swipe([100, 200], [300, 210]);
    expect(result.current.location.hash).toBe('#3');
    swipe([300, 200], [290, 400]);
    expect(result.current.location.hash).toBe('#3');
    act(() => {
      result.current.nav.gestures.onPointerUp(pointer(100, 210));
    });
    expect(result.current.location.hash).toBe('#3');

    act(() => {
      result.current.nav.gestures.onPointerDown(pointer(300, 200));
    });
    act(() => {
      result.current.nav.gestures.onPointerCancel();
    });
    act(() => {
      result.current.nav.gestures.onPointerUp(pointer(100, 210));
    });
    expect(result.current.location.hash).toBe('#3');
  });

  // Red when the index is kept in `useState` set once: a back button or an edited address would not move the deck.
  it('D10 a hash changed from outside (navigate #2, back, forward) moves index', () => {
    const { result } = renderNav(['/guide#1', '/guide#4'], undefined, 0);
    expect(result.current.nav.index).toBe(0);

    act(() => {
      void result.current.navigate('#2');
    });
    expect(result.current.nav.index).toBe(1);
    act(() => {
      void result.current.navigate('#5');
    });
    expect(result.current.nav.index).toBe(4);
    act(() => {
      void result.current.navigate(-1);
    });
    expect(result.current.nav.index).toBe(1);
    act(() => {
      void result.current.navigate(1);
    });
    expect(result.current.nav.index).toBe(4);
  });

  // Red when the control check of `onPointerDown` is removed: a drag that starts on a widget button would turn the slide.
  it('D36 a swipe that starts on a control does not change the index; the same one on plain content does', () => {
    const { result } = renderNav(['/guide#3']);
    const button = document.body.appendChild(document.createElement('button'));
    const content = document.body.appendChild(document.createElement('p'));
    const swipe = (target: Element): void => {
      act(() => {
        result.current.nav.gestures.onPointerDown(pointer(300, 200, target));
      });
      act(() => {
        result.current.nav.gestures.onPointerUp(pointer(100, 210, target));
      });
    };

    swipe(button);
    expect(result.current.location.hash).toBe('#3');
    swipe(content);
    expect(result.current.location.hash).toBe('#4');
  });

  // Red when a key steps from the index of the last render: two quick presses before the re-render both land on the same slide (the projector stays one behind, A24-1).
  it('D43 two ArrowRight before a re-render move two slides; End then ArrowLeft before a re-render is the one before the last', () => {
    const { result } = renderNav(['/guide#1']);
    const press = (key: string): void => {
      window.dispatchEvent(new KeyboardEvent('keydown', { key }));
    };

    act(() => {
      press('ArrowRight');
      press('ArrowRight');
    });
    expect(result.current.nav.index).toBe(2);
    expect(result.current.location.hash).toBe('#3');

    act(() => {
      press('End');
      press('ArrowLeft');
    });
    expect(result.current.location.hash).toBe('#5');
  });

  // Red when `latest` is written in `useEffect`: the write of the older index comes after the press at its commit, and the next press asks for the slide already shown.
  it('D46 a press at the commit of each of two steps, before the passive effects, is not lost: three ArrowRight from #1 end on #4', () => {
    const press = (): void => {
      window.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowRight' }));
    };
    const useEagerPresses = () => {
      const { index } = useDeckNavigation(COUNT);
      const shown = useRef(index);
      // React runs this in the commit, after the layout effects of the hook and before its passive ones.
      useLayoutEffect(() => {
        if (shown.current === index) return;
        shown.current = index;
        if (index <= 2) press();
      }, [index]);
      return useLocation().hash;
    };
    const { result } = renderHook(useEagerPresses, { wrapper: wrapperAt(['/guide#1']) });

    act(press);

    expect(result.current).toBe('#4');
  });
});
