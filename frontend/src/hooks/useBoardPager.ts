import { useEffect, useState } from 'react';

import { SCREEN_PAGE_INTERVAL_MS, SCREEN_PAGE_SIZE } from '@/constants/screenTexts';
import { pageCount } from '@/utils/screenView';

/** The page of the overall table now on the screen. */
export interface BoardPage {
  /** 0-based. */
  page: number;
  pageCount: number;
}

/**
 * Turns the pages of the overall table every `SCREEN_PAGE_INTERVAL_MS`; no timer for one page.
 * The page is clamped when the rows shrink.
 *
 * @param rowCount - rows of the whole overall table
 * @param pageSize - rows on one page (`SCREEN_FINAL_PAGE_SIZE` in the final view)
 */
export function useBoardPager(rowCount: number, pageSize: number = SCREEN_PAGE_SIZE): BoardPage {
  const count = pageCount(rowCount, pageSize);
  const [index, setIndex] = useState(0);

  useEffect(() => {
    if (count <= 1) return;
    const timer = setInterval(() => {
      setIndex((current) => (Math.min(current, count - 1) + 1) % count);
    }, SCREEN_PAGE_INTERVAL_MS);
    return () => {
      clearInterval(timer);
    };
  }, [count]);

  return { page: Math.min(index, count - 1), pageCount: count };
}
