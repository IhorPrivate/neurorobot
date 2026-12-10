import type { FeatureBranch } from '@/constants/features';

/**
 * Body of every stub of the skeleton: the signature is frozen, the logic belongs to a feature.
 *
 * @param owner - branch that replaces the stub with the implementation
 * @param _args - the stub's own parameters, passed only so that they count as used
 * @throws Error `not implemented: <owner>`, always
 */
export function notImplemented(owner: FeatureBranch, ..._args: unknown[]): never {
  throw new Error(`not implemented: ${owner}`);
}
