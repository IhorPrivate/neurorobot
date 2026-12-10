package ua.nure.neurorobot.participants.service;

import java.util.function.Function;

/** Runs player commands: locks, receipt, version check, handler, one version increment, receipt. */
public interface PlayerCommandExecutor {

    /**
     * @param command      the command
     * @param responseType class of the response DTO, to read a stored receipt
     * @param handler      the owning module's logic; runs under the locks, returns the response DTO
     * @throws ua.nure.neurorobot.infra.error.ApiException STATE_VERSION_CONFLICT, COMMAND_ID_REUSED, or whatever the handler throws
     */
    <R> CommandOutcome<R> execute(PlayerCommand command, Class<R> responseType, Function<PlayerContext, R> handler);
}
