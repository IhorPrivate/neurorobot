package ua.nure.neurorobot.infra.web;

/** Path constants shared by controllers, security rules and the OpenAPI document. */
public final class ApiPaths {

    /** Prefix of every REST route; the paths of {@code docs/contracts/openapi.yaml} are relative to it. */
    public static final String V1 = "/api/v1";

    /** STOMP endpoint of {@code docs/contracts/events.md}. */
    public static final String WEBSOCKET = "/ws";

    private ApiPaths() {
    }
}
