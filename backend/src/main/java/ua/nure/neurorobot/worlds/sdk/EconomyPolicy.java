package ua.nure.neurorobot.worlds.sdk;

/**
 * Currency rules of a world. Currency never influences the rating.
 *
 * @param startBudget               granted once at join
 * @param attemptParticipationGrant granted once per stage for the first attempt settled as SUCCESS or FAILURE
 * @param firstSuccessGrant         granted once per stage for the first successful attempt
 * @param personalBestGrant         granted for each later attempt that beats the participant's best of the stage
 * @param bonusGrant                granted once per stage per bonus item collected in a scored attempt
 */
public record EconomyPolicy(
        int startBudget, int attemptParticipationGrant, int firstSuccessGrant, int personalBestGrant, int bonusGrant) {}
