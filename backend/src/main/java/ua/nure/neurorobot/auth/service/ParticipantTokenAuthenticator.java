package ua.nure.neurorobot.auth.service;

import java.util.Optional;
import org.springframework.stereotype.Component;

/** Turns the {@code nr_player} cookie value into a {@link ParticipantPrincipal}. */
@Component
public class ParticipantTokenAuthenticator implements RoleTokenAuthenticator {

    private final ParticipantAuthService participants;

    /**
     * @param participants participant credential service
     */
    public ParticipantTokenAuthenticator(ParticipantAuthService participants) {
        this.participants = participants;
    }

    /** {@inheritDoc} */
    @Override
    public Role role() {
        return Role.PARTICIPANT;
    }

    /** {@inheritDoc} */
    @Override
    public String cookieName() {
        return "nr_player";
    }

    /** {@inheritDoc} */
    @Override
    public Optional<NrPrincipal> authenticate(String rawToken) {
        return participants.authenticate(rawToken).map(p -> (NrPrincipal) p);
    }
}
