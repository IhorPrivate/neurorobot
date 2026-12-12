package ua.nure.neurorobot.wallet.controller;

import static org.hamcrest.Matchers.hasItem;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.authentication;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ua.nure.neurorobot.auth.config.NrAuthenticationToken;
import ua.nure.neurorobot.auth.config.SecurityConfig;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.infra.error.ProblemResponseWriter;
import ua.nure.neurorobot.participants.service.CommandOutcome;
import ua.nure.neurorobot.wallet.dto.PurchaseDto;
import ua.nure.neurorobot.wallet.dto.PurchaseResponse;
import ua.nure.neurorobot.wallet.dto.ShopCatalogueResponse;
import ua.nure.neurorobot.wallet.dto.ShopItemDto;
import ua.nure.neurorobot.wallet.dto.WalletHistoryResponse;
import ua.nure.neurorobot.wallet.dto.WalletReason;
import ua.nure.neurorobot.wallet.dto.WalletSourceType;
import ua.nure.neurorobot.wallet.dto.WalletTransactionDto;
import ua.nure.neurorobot.wallet.service.ShopService;
import ua.nure.neurorobot.worlds.sdk.UpgradeKind;

/** The three wallet routes on the real security chain with the shop service mocked (rows S01 to S04). */
@WebMvcTest(controllers = WalletController.class)
@Import({SecurityConfig.class, ProblemResponseWriter.class})
class WalletControllerWebMvcTest {

    private static final Instant AT = Instant.parse("2026-12-10T10:00:00Z");

    private static final String VALID_PURCHASE = """
            {
              "commandId": "5f0c2f0e-8a35-4c0f-9d0b-0a7a3e3f9a11",
              "expectedStateVersion": 3,
              "upgradeKey": "sensor.hazard_ahead"
            }
            """;

    private final UUID participantId = UUID.randomUUID();

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private ShopService shopService;

    private RequestPostProcessor participant() {
        return authentication(new NrAuthenticationToken(new ParticipantPrincipal(participantId, UUID.randomUUID())));
    }

    private PurchaseResponse purchaseResponse() {
        return new PurchaseResponse(8L, new PurchaseDto(UUID.randomUUID(), 2, "sensor.hazard_ahead", 40, UUID.randomUUID(), null, AT),
                60, null);
    }

    @Test
    @DisplayName("S01 the shop and the history routes answer 200 with the service's body for the principal's participant")
    void S01_getRoutes_asParticipant_returnTheServiceBody() throws Exception {
        // red when the controller does not pass the principal's participant id: the mock answers null and the body is empty
        ShopItemDto item = new ShopItemDto("train.demo", UpgradeKind.TRAINING_PACK, "Demo training", "Free.", 0, List.of(1), 30,
                null, 3, 1, true, null);
        when(shopService.getShopCatalogue(participantId)).thenReturn(new ShopCatalogueResponse(1, 100, List.of(item)));
        WalletTransactionDto transaction = new WalletTransactionDto(UUID.randomUUID(), 100, 100, WalletReason.START_BUDGET,
                WalletSourceType.SESSION, null, AT);
        when(shopService.getWalletHistory(participantId)).thenReturn(new WalletHistoryResponse(100, List.of(transaction)));

        mvc.perform(get("/api/v1/player/shop").with(participant()))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.stage").value(1))
                .andExpect(jsonPath("$.walletBalance").value(100))
                .andExpect(jsonPath("$.items[0].key").value("train.demo"))
                .andExpect(jsonPath("$.items[0].purchasedAtStage").value(1));
        mvc.perform(get("/api/v1/player/wallet/transactions").with(participant()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balance").value(100))
                .andExpect(jsonPath("$.transactions[0].reason").value("START_BUDGET"));
    }

    @Test
    @DisplayName("S02 a replayed purchase carries Idempotent-Replay: true, a fresh one does not")
    void S02_purchase_replayHeader() throws Exception {
        // red when the header line is dropped (replayed) or always added (fresh)
        when(shopService.purchaseUpgrade(eq(participantId), any()))
                .thenReturn(new CommandOutcome<>(200, purchaseResponse(), true))
                .thenReturn(new CommandOutcome<>(200, purchaseResponse(), false));

        mvc.perform(post("/api/v1/player/upgrades").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_PURCHASE))
                .andExpect(status().isOk())
                .andExpect(header().string("Idempotent-Replay", "true"))
                .andExpect(jsonPath("$.walletBalance").value(60));
        mvc.perform(post("/api/v1/player/upgrades").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_PURCHASE))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Idempotent-Replay"));
    }

    @Test
    @DisplayName("S03 a missing commandId and a bad upgradeKey answer 400 VALIDATION_FAILED; no CSRF token answers 403 CSRF_INVALID")
    void S03_purchase_validationAndCsrf() throws Exception {
        // red when @Valid is removed from the request body, or the CSRF protection is lifted for the route
        String invalid = """
                {"expectedStateVersion": 3, "upgradeKey": "BAD KEY"}
                """;

        mvc.perform(post("/api/v1/player/upgrades").with(participant()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(invalid))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("commandId")))
                .andExpect(jsonPath("$.errors[*].field").value(hasItem("upgradeKey")));
        mvc.perform(post("/api/v1/player/upgrades").with(participant())
                        .contentType(MediaType.APPLICATION_JSON).content(VALID_PURCHASE))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("CSRF_INVALID"));
    }

    @Test
    @DisplayName("S04 without a principal the three routes answer 401 UNAUTHENTICATED")
    void S04_routes_withoutPrincipal_answer401() throws Exception {
        // red when /player/** is permitted without a participant
        mvc.perform(get("/api/v1/player/shop"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(post("/api/v1/player/upgrades").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(VALID_PURCHASE))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
        mvc.perform(get("/api/v1/player/wallet/transactions"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHENTICATED"));
    }
}
