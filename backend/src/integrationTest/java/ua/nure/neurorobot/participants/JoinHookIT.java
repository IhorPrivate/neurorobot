package ua.nure.neurorobot.participants;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import ua.nure.neurorobot.participants.ParticipantsItConfig.JoinHook;
import ua.nure.neurorobot.support.SessionFixture;

/** Row I12: a listener of {@code ParticipantJoined} at order 40 runs in the join transaction. */
class JoinHookIT extends AbstractParticipantsIT {

    @Autowired
    private JoinHook hook;

    @AfterEach
    void resetHook() {
        hook.failing.set(false);
    }

    private int balance(UUID participantId) {
        Integer balance = jdbc.queryForObject("SELECT wallet_balance FROM participant_state WHERE participant_id = ?",
                Integer.class, participantId);
        return balance;
    }

    @Test
    @DisplayName("I12 a hook at order 40 adds 100 in the join transaction (version stays 0); when it throws, no row of the join remains")
    void i12_inTransactionHook_commitsWithTheJoin_andRollsItBack() throws Exception {
        // red when ParticipantJoined is published after the commit: the hook's adjustBalance finds no transaction and fails
        SessionFixture session = newSession();
        Joined plain = join(session, "Plain");
        Joined hooked = join(session, "Hook One");

        assertThat(balance(hooked.participantId()) - balance(plain.participantId())).isEqualTo(JoinHook.BONUS);
        assertThat(balance(plain.participantId())).isEqualTo(100);
        assertThat(stateVersion(hooked.participantId())).isEqualTo(0L);

        hook.failing.set(true);
        HttpResponse<String> failed = post("/api/v1/join", joinBody(UUID.randomUUID(), session.sessionCode(), "Hook Two", "Bolt"), null);

        assertThat(failed.statusCode()).isEqualTo(500);
        assertThat(participantCount(session.sessionId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM participants WHERE session_id = ? AND alias = 'Hook Two'",
                Integer.class, session.sessionId())).isEqualTo(0);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM participant_credentials WHERE session_id = ?", Integer.class,
                session.sessionId())).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM wallet_transactions w JOIN participants p ON p.id = w.participant_id "
                + "WHERE p.session_id = ?", Integer.class, session.sessionId())).isEqualTo(2);
    }
}
