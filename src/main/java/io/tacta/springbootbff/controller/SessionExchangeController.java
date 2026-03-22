package io.tacta.springbootbff.controller;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@RestController
@Profile("mobile")
@RequestMapping("/session")
public class SessionExchangeController {

    private final JdbcTemplate jdbcTemplate;

    public SessionExchangeController(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @PostMapping("/exchange")
    public ResponseEntity<ProfileResponse> exchange(@RequestBody ExchangeRequest request,
                                                    HttpServletResponse response) {
        // Atomically delete and return the session_id and profile — enforces single-use at the DB level.
        List<Map<String, Object>> results = jdbcTemplate.queryForList(
                "DELETE FROM MOBILE_SESSION_EXCHANGE WHERE code = ? AND expires_at > NOW() RETURNING session_id, subject, issuer, name, email",
                request.code()
        );

        if (results.isEmpty()) {
            return ResponseEntity.badRequest().build();
        }

        Map<String, Object> row = results.getFirst();
        String sessionId = (String) row.get("session_id");
        String cookieValue = Base64.getUrlEncoder().withoutPadding()
                .encodeToString(sessionId.getBytes(StandardCharsets.UTF_8));

        response.addHeader("Set-Cookie",
                "SESSION=" + cookieValue + "; HttpOnly; Secure; SameSite=None; Path=/");

        ProfileResponse profile = new ProfileResponse(
                (String) row.get("subject"),
                (String) row.get("issuer"),
                (String) row.get("name"),
                (String) row.get("email")
        );

        return ResponseEntity.ok(profile);
    }

    public record ExchangeRequest(String code) {}

    public record ProfileResponse(String subject, String issuer, String name, String email) {}
}
