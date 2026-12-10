package ua.nure.neurorobot.worlds.sdk;

/** The single call to action of the final screen; null in a manifest that has none. */
public record CtaConfig(String title, String text, String url) {}
