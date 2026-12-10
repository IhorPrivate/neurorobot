package ua.nure.neurorobot.wallet.service;

import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/**
 * Skeleton stand-in for {@link WalletService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/09-wallet-upgrades} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubWalletService implements WalletService {

    @Override
    public WalletTransactionDto grant(UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType, UUID sourceId, String idempotencyKey) {
        throw new UnsupportedOperationException("WalletService.grant is not implemented yet (feature/09-wallet-upgrades)");
    }

    @Override
    public WalletTransactionDto spend(UUID participantId, int amount, WalletReason reason, WalletSourceType sourceType, UUID sourceId, String idempotencyKey) {
        throw new UnsupportedOperationException("WalletService.spend is not implemented yet (feature/09-wallet-upgrades)");
    }

    @Override
    public int balance(UUID participantId) {
        throw new UnsupportedOperationException("WalletService.balance is not implemented yet (feature/09-wallet-upgrades)");
    }

    @Override
    public List<WalletTransactionDto> history(UUID participantId) {
        return List.of();
    }
}
