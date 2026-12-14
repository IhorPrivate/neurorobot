package ua.nure.neurorobot.sessions.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.sessions.repository.GameSessionRepository;

/** Row U10: the join code alphabet and the uniqueness retry. */
class SessionCodeGeneratorTest {

    private static final Pattern CODE = Pattern.compile("^[A-HJ-NP-Z2-9]{6}$");

    private final GameSessionRepository sessions = mock(GameSessionRepository.class);
    private final SessionCodeGenerator generator = new SessionCodeGenerator(sessions);

    // red when: the alphabet holds 0, 1, I or O (or any other character), a code has another length, or a taken code
    // is returned without the existsByCode check or without a retry
    @Test
    void U10_newUniqueCode_alphabetAndRetry_tenTakenCodesGiveUp() {
        assertThat(SessionCodeGenerator.ALPHABET).isEqualTo("ABCDEFGHJKLMNPQRSTUVWXYZ23456789");
        Set<Character> distinct = new HashSet<>();
        for (char c : SessionCodeGenerator.ALPHABET.toCharArray()) {
            distinct.add(c);
        }
        assertThat(distinct).hasSize(32);
        for (int i = 0; i < 1000; i++) {
            assertThat(CODE.matcher(generator.newUniqueCode()).matches()).as("generated code " + i).isTrue();
        }
        assertThat(CODE.matcher(SessionCodeGenerator.randomCode(new Random(42))).matches()).isTrue();

        GameSessionRepository crowded = mock(GameSessionRepository.class);
        when(crowded.existsByCode(anyString())).thenReturn(true, true, false);
        String code = new SessionCodeGenerator(crowded).newUniqueCode();
        assertThat(CODE.matcher(code).matches()).isTrue();
        verify(crowded, times(3)).existsByCode(anyString());

        GameSessionRepository full = mock(GameSessionRepository.class);
        when(full.existsByCode(anyString())).thenReturn(true);
        assertThatThrownBy(() -> new SessionCodeGenerator(full).newUniqueCode())
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("10");
        verify(full, times(10)).existsByCode(anyString());
    }
}
