package ua.nure.neurorobot.auth.service;

import java.util.UUID;
import ua.nure.neurorobot.auth.dto.AdminLoginRequest;
import ua.nure.neurorobot.auth.dto.AdminMeResponse;

/**
 * Teacher login, logout and identity (routes {@code adminLogin}, {@code adminLogout}, {@code getAdminMe}).
 * Called by the controllers of this module only. Owner: {@code feature/01-admin-auth}.
 */
public interface AdminAuthService {

    /**
     * Checks the credentials and issues an admin token.
     *
     * @param request user name and password
     * @return the admin and the cookie header to set
     * @throws ua.nure.neurorobot.infra.error.ApiException INVALID_CREDENTIALS
     */
    AdminLoginResult adminLogin(AdminLoginRequest request);

    /**
     * Revokes the tokens of the admin.
     *
     * @param adminId the caller
     * @return {@code Set-Cookie} header value that removes {@code nr_admin}
     */
    String adminLogout(UUID adminId);

    /**
     * The authenticated teacher.
     *
     * @param adminId the caller
     * @return identity and expiry of the cookie
     */
    AdminMeResponse getAdminMe(UUID adminId);
}
