package ua.nure.neurorobot.participants.service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;
import ua.nure.neurorobot.infra.error.ApiException;
import ua.nure.neurorobot.infra.error.ProblemCode;

/**
 * Cleans and moderates the free texts of a pupil (alias and robot name): Unicode normalisation, white-space collapse,
 * the contract pattern, then the list of obscene fragments of {@code participants/alias-blocklist.txt}. Stems of that file
 * marked {@code +} are harmless words that contain a fragment ("барсук", "дебат"): they are blanked out before the
 * fragments are searched, so the text around them is still checked.
 */
@Component
public class AliasPolicy {

    private static final String RESOURCE = "participants/alias-blocklist.txt";
    private static final String ALLOWED_MARK = "+";
    private static final String BLANK = "#";
    private static final Pattern WHITE_SPACE = Pattern.compile("\\s+");
    private static final Pattern ALLOWED = Pattern.compile("^[\\p{L}\\p{N}][\\p{L}\\p{N} _-]{1,19}$");

    private final List<String> fragments;
    private final List<String> allowedStems;

    /** Loads the moderation list once. */
    public AliasPolicy() {
        List<String> lines = load();
        this.fragments = lines.stream().filter(line -> !line.startsWith(ALLOWED_MARK)).toList();
        this.allowedStems = lines.stream().filter(line -> line.startsWith(ALLOWED_MARK))
                .map(line -> line.substring(ALLOWED_MARK.length()).strip())
                .filter(stem -> !stem.isEmpty())
                .toList();
    }

    /**
     * Returns the text in its stored form.
     *
     * @param raw   text of the request
     * @param field name of the field, named in the error detail ({@code alias} or {@code robotName})
     * @return NFKC-normalised, trimmed text with single spaces
     * @throws ApiException ALIAS_REJECTED when the text breaks the pattern or contains a listed fragment
     */
    public String sanitise(String raw, String field) {
        if (raw == null) {
            throw rejected(field);
        }
        String text = Normalizer.normalize(raw, Normalizer.Form.NFKC).strip();
        text = WHITE_SPACE.matcher(text).replaceAll(" ");
        if (!ALLOWED.matcher(text).matches()) {
            throw rejected(field);
        }
        String probe = text.toLowerCase(Locale.ROOT).replace('ё', 'е')
                .replace(" ", "").replace("_", "").replace("-", "");
        for (String stem : allowedStems) {
            probe = probe.replace(stem, BLANK);
        }
        for (String fragment : fragments) {
            if (probe.contains(fragment)) {
                throw rejected(field);
            }
        }
        return text;
    }

    private static ApiException rejected(String field) {
        return new ApiException(ProblemCode.ALIAS_REJECTED, "The value of " + field + " is not allowed.");
    }

    private static List<String> load() {
        try (InputStream in = new ClassPathResource(RESOURCE).getInputStream();
             BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            return reader.lines()
                    .map(String::strip)
                    .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                    .map(line -> line.toLowerCase(Locale.ROOT).replace('ё', 'е'))
                    .toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + RESOURCE, e);
        }
    }
}
