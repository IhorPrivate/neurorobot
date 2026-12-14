package ua.nure.neurorobot.sessions.service;

import java.security.SecureRandom;
import java.util.random.RandomGenerator;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Creates join codes: six characters of an alphabet without 0, 1, I and O. */
@Component
public class SessionCodeGenerator {

    /** Characters a code is made of. */
    public static final String ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final int LENGTH = 6;
    private static final int MAX_TRIES = 10;

    private final GameSessionRepository sessions;
    private final SecureRandom random = new SecureRandom();

    /**
     * @param sessions used to check that a code is free
     */
    public SessionCodeGenerator(GameSessionRepository sessions) {
        this.sessions = sessions;
    }

    /**
     * A code that no session uses yet.
     *
     * @return six characters of {@link #ALPHABET}
     * @throws IllegalStateException when ten random codes in a row were taken
     */
    public String newUniqueCode() {
        for (int attempt = 0; attempt < MAX_TRIES; attempt++) {
            String code = randomCode(random);
            if (!sessions.existsByCode(code)) {
                return code;
            }
        }
        throw new IllegalStateException("No free session code after " + MAX_TRIES + " tries");
    }

    /**
     * One random code, without the uniqueness check.
     *
     * @param random source of randomness
     * @return six characters of {@link #ALPHABET}
     */
    static String randomCode(RandomGenerator random) {
        StringBuilder code = new StringBuilder(LENGTH);
        for (int i = 0; i < LENGTH; i++) {
            code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
        }
        return code.toString();
    }
}
