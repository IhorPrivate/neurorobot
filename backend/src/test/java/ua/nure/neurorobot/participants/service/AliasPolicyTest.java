package ua.nure.neurorobot.participants.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;

/** Rows U21 and U22: sanitising and moderation of aliases and robot names. */
class AliasPolicyTest {

    private final AliasPolicy policy = new AliasPolicy();

    private void assertRejected(String raw, String field) {
        assertThatThrownBy(() -> policy.sanitise(raw, field)).isInstanceOfSatisfying(ApiException.class, e -> {
            assertThat(e.code()).isEqualTo(ProblemCode.ALIAS_REJECTED);
            assertThat(e.getMessage()).contains(field);
        });
    }

    @Test
    @DisplayName("U21 sanitise collapses white space, folds full-width letters (NFKC) and rejects short or malformed text naming the field")
    void u21_sanitise_cleansTheText() {
        // red when the white-space collapse is dropped: "Robo   One  " keeps its inner run of spaces
        assertThat(policy.sanitise("Robo   One  ", "alias")).isEqualTo("Robo One");
        assertThat(policy.sanitise("Ｒｏｂｏ", "alias")).isEqualTo("Robo");
        assertThat(policy.sanitise("  Bolt_7-x ", "robotName")).isEqualTo("Bolt_7-x");

        assertRejected("A", "alias");
        assertRejected("   a   ", "robotName");
        assertRejected("<b>x</b>", "alias");
        assertRejected("-Robo", "robotName");
        assertRejected("R".repeat(21), "alias");
        assertRejected(null, "robotName");
        assertThat(policy.sanitise("R".repeat(20), "alias")).hasSize(20);
    }

    @Test
    @DisplayName("U22 a listed fragment is rejected in any case and split by underscore, hyphen or space; clean names pass")
    void u22_sanitise_moderatesTheText() {
        // red when only whole words are matched: the embedded and the split fragments pass
        for (String text : new String[] {"FUCK", "Fu_ck", "f-u-c-k", "f u c k", "xShitx", "Big Bitch 7"}) {
            assertRejected(text, "alias");
            assertRejected(text, "robotName");
        }
        assertRejected("ДолбоЁб", "alias");
        assertRejected("Ху_Й", "robotName");

        for (String clean : new String[] {"Robo One", "Bolt_7", "Captain Nova", "Russian", "Ukrainian", "English",
                "Мір 2"}) {
            assertThat(policy.sanitise(clean, "alias")).isEqualTo(clean);
        }
    }

    @Test
    @DisplayName("U47 harmless words that contain a listed fragment (allowed stems) pass; the text around a stem is still moderated")
    void u47_sanitise_allowedStems() {
        // red when the allowed-stem replacement is skipped: the harmless names are refused as obscene
        for (String clean : new String[] {"\u0411\u0430\u0440\u0441\u0443\u043a\u0438", "\u0411\u0430\u0440\u0441\u0443\u043a\u0430",
                "\u0414\u0435\u0431\u0430\u0442\u044b", "\u041a\u043e\u043b\u0435\u0431\u0430\u043b", "Scunthorpe",
                "\u0421\u0442\u0440\u0430\u0445\u0443\u0439", "\u0421\u043f\u0438\u0434\u0440\u0430\u043d",
                "\u041f\u0456\u0434\u0440\u0438\u0432\u043d\u0438\u043a", "\u041f\u0456\u0434\u0440\u0430\u0445\u0443\u043d\u043e\u043a",
                "\u041d\u0435\u0431\u0430\u043d\u0430\u043b\u044c\u043d\u044b\u0439"}) {
            assertThat(policy.sanitise(clean, "alias")).isEqualTo(clean);
        }

        assertRejected("\u0411\u0430\u0440\u0441\u0443\u043a\u0438 \u0441\u0443\u043a\u0430", "alias");
        assertRejected("\u0414\u0435\u0431\u0430\u0442\u044b\u0435\u0431\u0430\u0442\u044c", "robotName");
        assertRejected("xShitx", "alias");
    }
}
