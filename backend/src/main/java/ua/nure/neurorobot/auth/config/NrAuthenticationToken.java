package ua.nure.neurorobot.auth.config;

import java.util.List;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import ua.nure.neurorobot.auth.service.NrPrincipal;

/**
 * The {@code Authentication} of a request or socket whose cookie token was accepted. The principal is the
 * {@link NrPrincipal}; the single authority is {@code ROLE_ADMIN}, {@code ROLE_PARTICIPANT} or {@code ROLE_SCREEN}.
 */
public class NrAuthenticationToken extends AbstractAuthenticationToken {

    private static final long serialVersionUID = 1L;

    private final transient NrPrincipal principal;

    /**
     * @param principal the authenticated caller
     */
    public NrAuthenticationToken(NrPrincipal principal) {
        super(List.of(new SimpleGrantedAuthority("ROLE_" + principal.role().name())));
        this.principal = principal;
        setAuthenticated(true);
    }

    @Override
    public Object getCredentials() {
        return "";
    }

    @Override
    public Object getPrincipal() {
        return principal;
    }

    @Override
    public String getName() {
        return principal.getName();
    }
}
