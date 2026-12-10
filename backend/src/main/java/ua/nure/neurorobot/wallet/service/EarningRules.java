package ua.nure.neurorobot.wallet.service;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.nure.neurorobot.participants.service.ParticipantDirectory;
import ua.nure.neurorobot.sessions.service.SessionWorld;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.worlds.sdk.EconomyPolicy;

/**
 * Earning rules of the world's {@link EconomyPolicy}, applied when an attempt is settled. Each grant has its own
 * idempotency key, so settling twice pays once. The caller must not call it for an aborted attempt.
 */
@Service
@Transactional
public class EarningRules implements AttemptRewards {

    private final LedgerWalletService ledger;
    private final WalletCatalogue catalogue;
    private final ParticipantDirectory directory;

    /**
     * @param ledger    the ledger
     * @param catalogue world economy
     * @param directory resolves the session of a participant
     */
    public EarningRules(LedgerWalletService ledger, WalletCatalogue catalogue, ParticipantDirectory directory) {
        this.ledger = ledger;
        this.catalogue = catalogue;
        this.directory = directory;
    }

    @Override
    public int grantForAttempt(UUID participantId, AttemptRewardInput input) {
        UUID sessionId = directory.sessionIdOf(participantId);
        SessionWorld world = catalogue.worldOfSession(sessionId);
        EconomyPolicy economy = catalogue.economy(world.worldKey(), world.worldVersion());
        int stage = input.stageNo();
        Grant grant = new Grant(sessionId, participantId, input.attemptId());
        int total = 0;
        if (input.firstSettledOfStage()) {
            total += grant.pay(economy.attemptParticipationGrant(), WalletReason.ATTEMPT_PARTICIPATION,
                    "stage:" + stage + ":participation");
        }
        if (input.success() && input.firstSuccessOfStage()) {
            total += grant.pay(economy.firstSuccessGrant(), WalletReason.FIRST_SUCCESS, "stage:" + stage + ":first-success");
        }
        if (input.success() && input.improvedPreviousBest() && !input.firstSuccessOfStage()) {
            total += grant.pay(economy.personalBestGrant(), WalletReason.PERSONAL_BEST, "attempt:" + input.attemptId() + ":best");
        }
        List<String> collected = input.collectedRewardIds();
        if (collected != null) {
            Set<String> distinct = new LinkedHashSet<>(collected);
            for (String rewardId : distinct) {
                total += grant.pay(economy.bonusGrant(), WalletReason.BONUS_COLLECTED, "stage:" + stage + ":bonus:" + rewardId);
            }
        }
        return total;
    }

    /** One attempt's grants; each one is skipped when its value is 0 and counts only when newly written. */
    private final class Grant {

        private final UUID sessionId;
        private final UUID participantId;
        private final UUID attemptId;

        private Grant(UUID sessionId, UUID participantId, UUID attemptId) {
            this.sessionId = sessionId;
            this.participantId = participantId;
            this.attemptId = attemptId;
        }

        private int pay(int amount, WalletReason reason, String key) {
            if (amount <= 0) {
                return 0;
            }
            LedgerWrite written = ledger.write(sessionId, participantId, amount, reason, WalletSourceType.ATTEMPT, attemptId, key);
            return written.created() ? amount : 0;
        }
    }
}
