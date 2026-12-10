package ua.nure.neurorobot.wallet.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.participants.service.PlayerContext;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/**
 * Skeleton stand-in for {@link TrainingPackSales} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/09-wallet-upgrades} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubTrainingPackSales implements TrainingPackSales {

    @Override
    public PackPurchase buy(PlayerContext context, String packKey, UUID commandId) {
        throw new UnsupportedOperationException("TrainingPackSales.buy is not implemented yet (feature/09-wallet-upgrades)");
    }

    @Override
    public WalletTransactionDto refund(UUID participantId, UUID trainingJobId, int amount) {
        throw new UnsupportedOperationException("TrainingPackSales.refund is not implemented yet (feature/09-wallet-upgrades)");
    }
}
