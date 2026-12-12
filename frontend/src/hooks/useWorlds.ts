import { useEffect, useState } from 'react';

import { listWorlds } from '@/services/worldService';
import type { WorldSummaryDto } from '@/types';

/** Result of `useWorlds`. */
export interface UseWorldsResult {
  worlds: WorldSummaryDto[];
  loading: boolean;
}

/**
 * Worlds a session can be created for. A failed load leaves the list empty.
 *
 * @returns the worlds and their loading state
 */
export function useWorlds(): UseWorldsResult {
  const [worlds, setWorlds] = useState<WorldSummaryDto[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    let current = true;
    listWorlds().then(
      (answer) => {
        if (!current) return;
        setWorlds(answer.items);
        setLoading(false);
      },
      () => {
        if (current) setLoading(false);
      },
    );
    return () => {
      current = false;
    };
  }, []);

  return { worlds, loading };
}
