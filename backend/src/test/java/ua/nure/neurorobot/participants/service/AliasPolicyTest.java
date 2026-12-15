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
    @DisplayName("U47 / BT-7 harmless words that contain a listed fragment (allowed stems) pass; case forms of a listed word and the text around a stem are still refused")
    void u47_sanitise_allowedStems() {
        // red when the allowed-stem replacement is skipped (the harmless names are refused as obscene) or when a stem
        // is too short again ("підри", "підру": the listed case forms below pass)
        for (String clean : new String[] {"Барсуки", "Барсука", "Дебаты", "Колебал", "Scunthorpe", "Страхуй", "Спидран",
                "Підривник", "Підрахунок", "Підручник", "Підруга", "Підрозділ", "Підросток", "Підряд", "Небанальный"}) {
            assertThat(policy.sanitise(clean, "alias")).isEqualTo(clean);
        }

        assertRejected("Барсуки сука", "alias");
        assertRejected("Дебатыебать", "robotName");
        assertRejected("xShitx", "alias");
        // LS-2t: "Підрах" is refused (only "підраху" is an allowed stem); red when the stem is reverted to "+підрах"
        // BT-7: case forms of the listed word are refused, none of them is an allowed stem
        for (String listed : new String[] {"Підри", "Підра", "Підру", "Підром", "Підр", "Підрів", "Підрах"}) {
            assertRejected(listed, "alias");
            assertRejected(listed, "robotName");
        }
    }
}
