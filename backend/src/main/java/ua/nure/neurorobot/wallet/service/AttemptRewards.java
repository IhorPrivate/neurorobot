package ua.nure.neurorobot.wallet.service;

import java.util.UUID;

/** Earning rules of the world's EconomyPolicy, used by {@code attempts} when it settles an attempt. */
public interface AttemptRewards {

    /** Grants what the rules give for this attempt, each grant under its own idempotency key. @return currency granted */
    int grantForAttempt(UUID participantId, AttemptRewardInput input);
}
