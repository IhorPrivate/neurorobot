package ua.nure.neurorobot.wallet.service;

import java.util.UUID;
import org.springframework.stereotype.Service;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.wallet.dto.PurchaseRequest;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.WalletHistoryResponse;

/**
 * Skeleton stand-in for {@link ShopService} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/09-wallet-upgrades} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubShopService implements ShopService {

    @Override
    public ShopCatalogueResponse getShopCatalogue(UUID participantId) {
        throw new UnsupportedOperationException("ShopService.getShopCatalogue is not implemented yet (feature/09-wallet-upgrades)");
    }

    @Override
    public CommandOutcome<PurchaseResponse> purchaseUpgrade(UUID participantId, PurchaseRequest request) {
        throw new UnsupportedOperationException("ShopService.purchaseUpgrade is not implemented yet (feature/09-wallet-upgrades)");
    }

    @Override
    public WalletHistoryResponse getWalletHistory(UUID participantId) {
        throw new UnsupportedOperationException("ShopService.getWalletHistory is not implemented yet (feature/09-wallet-upgrades)");
    }
}
