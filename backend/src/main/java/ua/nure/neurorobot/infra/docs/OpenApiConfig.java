package ua.nure.neurorobot.infra.docs;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import java.util.Map;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import ua.nure.neurorobot.infra.web.ApiPaths;

/**
 * The generated OpenAPI document ({@code /v3/api-docs}, Swagger UI). It has the shape of the frozen contract
 * {@code docs/contracts/openapi.yaml}: one server {@code /api/v1}, paths relative to it, the three cookie security
 * schemes. Served only when {@code neurorobot.docs.enabled} is true.
 */
@Configuration
public class OpenApiConfig {

    /** Name of the security scheme of the teacher cookie. */
    public static final String ADMIN_COOKIE = "adminCookie";

    /** Name of the security scheme of the participant cookie. */
    public static final String PARTICIPANT_COOKIE = "participantCookie";

    /** Name of the security scheme of the projector cookie. */
    public static final String SCREEN_COOKIE = "screenCookie";

    /**
     * Header of the document: title, version, server and security schemes.
     *
     * @return the base document springdoc adds the operations to
     */
    @Bean
    OpenAPI neurorobotOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("NeuroRobot API")
                        .version("1.1.0")
                        .description("REST API of the NeuroRobot backend. The frozen contract is docs/contracts/openapi.yaml; "
                                + "realtime events are described in docs/contracts/events.md.")
                        .license(new License().name("MIT").identifier("MIT")))
                .servers(List.of(new Server().url(ApiPaths.V1).description("Same origin as the SPA.")))
                .components(new Components()
                        .addSecuritySchemes(ADMIN_COOKIE, cookie("nr_admin", "Opaque teacher token. HttpOnly, Secure, SameSite=Strict."))
                        .addSecuritySchemes(PARTICIPANT_COOKIE,
                                cookie("nr_player", "Opaque participant token bound to one participant of one session."))
                        .addSecuritySchemes(SCREEN_COOKIE, cookie("nr_screen", "Read-only projector token bound to one session.")));
    }

    /**
     * Makes the paths relative to the server {@code /api/v1}, as the contract writes them.
     *
     * @return the customizer springdoc applies to the generated document
     */
    @Bean
    OpenApiCustomizer apiPrefixCustomizer() {
        return openApi -> {
            Paths original = openApi.getPaths();
            if (original == null) {
                return;
            }
            Paths relative = new Paths();
            for (Map.Entry<String, PathItem> entry : original.entrySet()) {
                String path = entry.getKey();
                relative.addPathItem(path.startsWith(ApiPaths.V1 + "/") ? path.substring(ApiPaths.V1.length()) : path, entry.getValue());
            }
            openApi.setPaths(relative);
        };
    }

    private static SecurityScheme cookie(String name, String description) {
        return new SecurityScheme().type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name(name).description(description);
    }
}
