package ua.nure.neurorobot.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Values of the schema {@code WalletSourceType} of the REST contract. */
@Schema(description = "Values of the schema `WalletSourceType` of the REST contract.")
public enum WalletSourceType {
    SESSION,
    ATTEMPT,
    TRAINING_JOB,
    PURCHASE
}
