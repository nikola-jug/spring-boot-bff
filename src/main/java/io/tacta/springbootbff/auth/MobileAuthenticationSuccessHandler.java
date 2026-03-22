package io.tacta.springbootbff.auth;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;

@Component
@Profile("mobile")
public class MobileAuthenticationSuccessHandler implements AuthenticationSuccessHandler {

    private final JdbcTemplate jdbcTemplate;

    @Value("${bff.ui-base-url}")
    private String uiBaseUrl;

    public MobileAuthenticationSuccessHandler(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request,
                                        HttpServletResponse response,
                                        Authentication authentication) throws IOException {
        HttpSession session = request.getSession(false);
        String sessionId = session.getId();
        String code = UUID.randomUUID().toString();
        Instant expiresAt = Instant.now().plusSeconds(30);

        String subject = "";
        String issuer = "";
        String name = "";
        String email = "";
        if (authentication.getPrincipal() instanceof OidcUser oidcUser) {
            subject = oidcUser.getSubject() != null ? oidcUser.getSubject() : "";
            issuer = oidcUser.getIssuer() != null ? oidcUser.getIssuer().toString() : "";
            name = oidcUser.getFullName() != null ? oidcUser.getFullName() : "";
            email = oidcUser.getEmail() != null ? oidcUser.getEmail() : "";
        }

        jdbcTemplate.update(
                "INSERT INTO MOBILE_SESSION_EXCHANGE (code, session_id, expires_at, subject, issuer, name, email) VALUES (?, ?, ?, ?, ?, ?, ?)",
                code, sessionId, Timestamp.from(expiresAt), subject, issuer, name, email
        );

        response.sendRedirect(uiBaseUrl + "?code=" + code);
    }

    @Scheduled(fixedRate = 60_000)
    public void purgeExpiredCodes() {
        jdbcTemplate.update("DELETE FROM MOBILE_SESSION_EXCHANGE WHERE expires_at <= NOW()");
    }
}
