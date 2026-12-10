package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code WalletReason} of the REST contract. */
@Schema(description = "Values of the schema `WalletReason` of the REST contract.")
public enum WalletReason {
    START_BUDGET,
    ATTEMPT_PARTICIPATION,
    FIRST_SUCCESS,
    PERSONAL_BEST,
    BONUS_COLLECTED,
    TRAINING_PURCHASE,
    UPGRADE_PURCHASE,
    REFUND
}
