package ua.nure.neurorobot.realtime.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import ua.nure.neurorobot.auth.service.AdminPrincipal;
import ua.nure.neurorobot.auth.service.ParticipantPrincipal;
import ua.nure.neurorobot.auth.service.ScreenPrincipal;
import ua.nure.neurorobot.auth.service.SessionAccessResolver;

/** Rows U01 to U08 and U13: the subscription rules of events.md section 2. */
class SubscriptionAuthorizerTest {

    private static final UUID SESSION = UUID.fromString("1a1a1a1a-2b2b-3c3c-4d4d-5e5e5e5e5e5e");
    private static final UUID OTHER_SESSION = UUID.fromString("66666666-7777-8888-9999-000000000000");
    private static final UUID PARTICIPANT = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
    private static final UUID ADMIN = UUID.fromString("12121212-3434-5656-7878-909090909090");

    private final SessionAccessResolver resolver = mock(SessionAccessResolver.class);
    private final SubscriptionAuthorizer authorizer = new SubscriptionAuthorizer(resolver);

    private final ParticipantPrincipal player = new ParticipantPrincipal(PARTICIPANT, SESSION);
    private final AdminPrincipal admin = new AdminPrincipal(ADMIN, "teacher");
    private final ScreenPrincipal screen = new ScreenPrincipal(SESSION);

    private static String session(UUID id) {
        return "/topic/session." + id;
    }

    private static String adminTopic(UUID id) {
        return "/topic/admin." + id;
    }

    private static String screenTopic(UUID id) {
        return "/topic/screen." + id;
    }

    // U01: goes red when the topic id is compared with a constant instead of principal.sessionId().
    @Test
    void U01_player_mayUseOwnSessionTopicAndOwnQueue() {
        assertThat(authorizer.mayAccess(player, session(SESSION))).isTrue();
        assertThat(authorizer.mayAccess(player, "/user/queue/player")).isTrue();
        assertThat(authorizer.mayAccess(new ParticipantPrincipal(PARTICIPANT, OTHER_SESSION), session(SESSION))).isFalse();
    }

    // U02: goes red when the session id comparison is dropped for players.
    @Test
    void U02_player_isRefusedOnTheTopicOfAnotherSession() {
        assertThat(authorizer.mayAccess(player, session(OTHER_SESSION))).isFalse();
    }

    // U03: goes red when every topic family is allowed to players.
    @Test
    void U03_player_isRefusedOnAdminAndScreenTopics() {
        assertThat(authorizer.mayAccess(player, adminTopic(SESSION))).isFalse();
        assertThat(authorizer.mayAccess(player, screenTopic(SESSION))).isFalse();
    }

    // U04: goes red when admins are always refused.
    @Test
    void U04_admin_ownerMaySubscribeSessionAndAdminTopic() {
        when(resolver.isAdminOfSession(ADMIN, SESSION)).thenReturn(true);

        assertThat(authorizer.mayAccess(admin, session(SESSION))).isTrue();
        assertThat(authorizer.mayAccess(admin, adminTopic(SESSION))).isTrue();
    }

    // U05: goes red when isAdminOfSession is not asked.
    @Test
    void U05_admin_notOwnerIsRefusedOnBothTopics() {
        when(resolver.isAdminOfSession(any(), any())).thenReturn(false);

        assertThat(authorizer.mayAccess(admin, session(SESSION))).isFalse();
        assertThat(authorizer.mayAccess(admin, adminTopic(SESSION))).isFalse();
    }

    // U06: goes red when ADMIN is treated like SCREEN.
    @Test
    void U06_admin_isRefusedOnPlayerQueueAndScreenTopic() {
        when(resolver.isAdminOfSession(any(), any())).thenReturn(true);

        assertThat(authorizer.mayAccess(admin, "/user/queue/player")).isFalse();
        assertThat(authorizer.mayAccess(admin, screenTopic(SESSION))).isFalse();
    }

    // U07: goes red when the screen session id check is skipped.
    @Test
    void U07_screen_ownSessionAndScreenTopicOnly() {
        when(resolver.isAdminOfSession(any(), any())).thenReturn(true);

        assertThat(authorizer.mayAccess(screen, session(SESSION))).isTrue();
        assertThat(authorizer.mayAccess(screen, screenTopic(SESSION))).isTrue();
        assertThat(authorizer.mayAccess(screen, session(OTHER_SESSION))).isFalse();
        assertThat(authorizer.mayAccess(screen, screenTopic(OTHER_SESSION))).isFalse();
        assertThat(authorizer.mayAccess(screen, adminTopic(SESSION))).isFalse();
        assertThat(authorizer.mayAccess(screen, "/user/queue/player")).isFalse();
    }

    static Stream<String> malformedDestinations() {
        return Stream.of(
                "/topic/session.*",
                "/topic/session.abc",
                "/topic/session." + SESSION.toString().toUpperCase(),
                "/topic/session." + SESSION + ".x",
                "/topic/session." + SESSION + "/x",
                "/user/" + PARTICIPANT + "/queue/player",
                "/queue/player");
    }

    // U08: goes red when the exact shape parsing is replaced by startsWith.
    @ParameterizedTest(name = "U08 refused: {0}")
    @MethodSource("malformedDestinations")
    void U08_malformedAndWildcardDestinations_areRefusedForEveryRole(String destination) {
        when(resolver.isAdminOfSession(any(), any())).thenReturn(true);

        assertThat(authorizer.mayAccess(player, destination)).isFalse();
        assertThat(authorizer.mayAccess(admin, destination)).isFalse();
        assertThat(authorizer.mayAccess(screen, destination)).isFalse();
    }

    // U08 (null cases): goes red when null is not refused.
    @Test
    void U08_nullDestinationAndNullPrincipal_areRefused() {
        assertThat(authorizer.mayAccess(player, null)).isFalse();
        assertThat(authorizer.mayAccess(admin, null)).isFalse();
        assertThat(authorizer.mayAccess(screen, null)).isFalse();
        assertThat(authorizer.mayAccess(null, "/user/queue/player")).isFalse();
    }

    // U13: goes red when the resolver exception propagates or the answer is true.
    @Test
    void U13_admin_whenTheResolverThrows_isRefused() {
        when(resolver.isAdminOfSession(any(), any())).thenThrow(new UnsupportedOperationException("stub"));

        assertThat(authorizer.mayAccess(admin, session(SESSION))).isFalse();
        assertThat(authorizer.mayAccess(admin, adminTopic(SESSION))).isFalse();
    }
}
