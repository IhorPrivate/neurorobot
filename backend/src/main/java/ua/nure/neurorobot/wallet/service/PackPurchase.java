package ua.nure.neurorobot.wallet.service;

import java.util.UUID;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;

/**
 * A bought training pack.
 *
 * @param purchaseId  row of purchases
 * @param packKey     the pack
 * @param episodes    episodes it pays for
 * @param price       currency charged, 0 for a free pack
 * @param transaction the charge, null for a free pack
 * @param balance     balance after the charge
 */
public record PackPurchase(UUID purchaseId, String packKey, int episodes, int price, WalletTransactionDto transaction, int balance) {}
