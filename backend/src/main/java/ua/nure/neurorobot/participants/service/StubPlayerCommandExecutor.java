package ua.nure.neurorobot.participants.service;

import java.util.function.Function;
import org.springframework.stereotype.Service;

/**
 * Skeleton stand-in for {@link PlayerCommandExecutor} (architecture section a.2): queries answer with the empty value,
 * everything else throws {@link UnsupportedOperationException}, which REST answers as 501.
 * Owner: {@code feature/07-participants} deletes this class in the commit that adds the real implementation.
 */
@Service
public class StubPlayerCommandExecutor implements PlayerCommandExecutor {

    @Override
    public <R> CommandOutcome<R> execute(PlayerCommand command, Class<R> responseType, Function<PlayerContext, R> handler) {
        throw new UnsupportedOperationException("PlayerCommandExecutor.execute is not implemented yet (feature/07-participants)");
    }
}
