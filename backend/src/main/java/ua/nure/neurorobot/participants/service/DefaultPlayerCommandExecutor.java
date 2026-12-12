package ua.nure.neurorobot.participants.service;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;
import ua.nure.neurorobot.participants.model.CommandReceipt;
import ua.nure.neurorobot.participants.model.CommandReceiptId;
import ua.nure.neurorobot.participants.repository.CommandReceiptRepository;

/**
 * The player command pipeline (architecture b.3): locks, receipt, version check, handler, one version increment, receipt.
 * A handler exception rolls everything back and stores no receipt.
 */
@Service
public class DefaultPlayerCommandExecutor implements PlayerCommandExecutor {

    private final StateHead head;
    private final CommandReceiptRepository receipts;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    /**
     * @param head     lock and version helper
     * @param receipts stored answers
     * @param jsonMapper application mapper (Jackson 3)
     * @param clock    application clock
     */
    DefaultPlayerCommandExecutor(StateHead head, CommandReceiptRepository receipts, JsonMapper jsonMapper, Clock clock) {
        this.head = head;
        this.receipts = receipts;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    @Transactional
    public <R> CommandOutcome<R> execute(PlayerCommand command, Class<R> responseType, Function<PlayerContext, R> handler) {
        UUID participantId = command.participantId();
        StateHead.Locked locked = head.lock(participantId);
        String requestHash = hash(command.request());

        Optional<CommandReceipt> stored = receipts.findById(new CommandReceiptId(participantId, command.commandId()));
        if (stored.isPresent()) {
            CommandReceipt receipt = stored.get();
            if (!receipt.getRequestHash().equals(requestHash) || !receipt.getCommandType().equals(command.commandType())) {
                throw new ApiException(ProblemCode.COMMAND_ID_REUSED, "The command id was used for another request.");
            }
            R body = jsonMapper.treeToValue(receipt.getResultPayload(), responseType);
            return new CommandOutcome<>(receipt.getResponseStatus(), body, true);
        }

        long current = locked.state().getStateVersion();
        if (command.expectedStateVersion() != current) {
            throw new ApiException(ProblemCode.STATE_VERSION_CONFLICT,
                    "The state changed; reload it and repeat the command.", current);
        }

        PlayerContext context = head.bumpOnce(locked);
        R body = handler.apply(context);

        JsonNode payload = jsonMapper.valueToTree(body);
        CommandReceipt receipt = new CommandReceipt();
        receipt.setId(new CommandReceiptId(participantId, command.commandId()));
        receipt.setCommandType(command.commandType());
        receipt.setRequestHash(requestHash);
        receipt.setResponseStatus(command.successStatus());
        receipt.setResultPayload(payload);
        receipt.setStateVersionAfter(locked.state().getStateVersion());
        receipt.setCreatedAt(clock.instant());
        receipts.save(receipt);
        return new CommandOutcome<>(command.successStatus(), body, false);
    }

    private String hash(Object request) {
        byte[] json = jsonMapper.writeValueAsBytes(request);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(json));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
