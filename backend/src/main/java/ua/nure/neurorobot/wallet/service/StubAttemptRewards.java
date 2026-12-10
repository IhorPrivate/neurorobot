package ua.nure.neurorobot.wallet.service;

import java.util.UUID;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link AttemptRewards} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/09-wallet-upgrades} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubAttemptRewards implements AttemptRewards {

    @Override
    public int grantForAttempt(UUID participantId, AttemptRewardInput input) {
        throw new UnsupportedOperationException("AttemptRewards.grantForAttempt is not implemented yet (feature/09-wallet-upgrades)");
    }
}
