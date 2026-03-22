# spring-boot-bff

Spring Cloud Gateway (WebMVC) acting as the Backend-for-Frontend. It is the only component that the browser talks to directly (aside from the identity providers during login). Frontends never see OAuth2 tokens — they interact exclusively through a session cookie.

## Purpose

- Confidential OAuth2 client to both the in-house Auth Server and Keycloak
- Exchanges authorization codes for tokens server-side (PKCE required)
- Proxies authenticated API calls to the Resource Server, forwarding access tokens via `TokenRelay`
- Stores sessions in PostgreSQL via Spring Session JDBC

## Architecture

```
Browser / Mobile App
       │  session cookie (SameSite=None; Secure)
       ▼
spring-boot-bff  ──── /oauth2/authorization/{registrationId} ──▶ Auth Server / Keycloak
       │                                                              │
       │  /login/oauth2/code/{registrationId} ◀────────────────────┘
       │
       │  TokenRelay (Bearer token in header)
       ▼
spring-boot-resource-server
```

Two profiles share the same codebase but run as separate containers:

| Profile | Container | Port | DB Schema |
|---|---|---|---|
| `web` | `spring-boot-web-bff` | 8080 | `web` |
| `mobile` | `spring-boot-mobile-bff` | 8082 | `mobile` |

### Mobile profile — session exchange

The mobile BFF adds a dedicated auth flow for native apps, which cannot receive OAuth2 redirects the same way a browser can.

After a successful login, `MobileAuthenticationSuccessHandler` generates a short-lived UUID code (30 s TTL), stores it alongside the session ID and the user's profile claims in the `MOBILE_SESSION_EXCHANGE` table, and redirects to `myapp://callback?code=<uuid>`. The native app intercepts the `myapp://` URI, extracts the code, and POSTs it to `POST /session/exchange`.

`SessionExchangeController` atomically validates and deletes the code (preventing replay), sets `Set-Cookie: SESSION=...` in the response, and returns the user's profile (`subject`, `issuer`, `name`, `email`) directly in the response body. Returning profile data inline avoids a separate `/api/profile` round-trip before the session cookie is reliably available in the WebView.

The `MOBILE_SESSION_EXCHANGE` table is managed by Flyway:
- `V3` — creates the table with `code`, `session_id`, `expires_at`
- `V4` — adds `subject`, `issuer`, `name`, `email` columns

Expired codes are purged every 60 seconds by a `@Scheduled` method on `MobileAuthenticationSuccessHandler`.

## Running

Build the JAR first, then start with Docker Compose (run from this directory):

```bash
./mvnw clean package -DskipTests
docker compose up -d --build spring-boot-web-bff    # web BFF
docker compose up -d --build spring-boot-mobile-bff # mobile BFF
```

The compose file also includes a PostgreSQL database (`docker-compose-database.yaml`).

The BFF depends on the Auth Server and Keycloak being reachable for OIDC discovery at startup — start those first.

## Configuration

| Property | Env var | Default |
|---|---|---|
| Auth Server issuer URI | `AUTH_SERVER_ISSUER_URI` | `https://spring-boot-auth-server:9000` |
| Keycloak issuer URI | `KEYCLOAK_ISSUER_URI` | `https://oidc-identity-provider:8443/realms/bff` |
| Resource Server URI | `RESOURCE_SERVER_URI` | `https://spring-boot-resource-server:8090` |
| Post-login redirect URL (`web`) | `UI_BASE_URL` | `https://localhost/profile` |
| CORS allowed origin (`web`) | `UI_ORIGIN` | `https://localhost` |
| Post-login redirect URL (`mobile`) | `UI_BASE_URL` | `myapp://callback` |
| CORS allowed origins (`mobile`) | `UI_ORIGIN` | `capacitor://localhost,http://localhost,https://localhost` |
| Post-logout redirect URI (`mobile`) | `POST_LOGOUT_REDIRECT_URI` | `myapp://callback` |

## Security

- **PKCE** is applied globally via `DefaultOAuth2AuthorizationRequestResolver` with `OAuth2AuthorizationRequestCustomizers.withPkce()`. It is required by the Auth Server and harmless for Keycloak.
- **Session cookie** is `SameSite=None; Secure` — configured in `application.yaml` under `server.servlet.session.cookie`. The Angular UI and BFF are on different origins, so `SameSite=None` is necessary for the cookie to be included in cross-site requests.
- **CORS** is configured on the BFF for the Angular UI origin with `allowCredentials=true`.
- **Authentication entry point** returns HTTP 401 for `application/json` requests (API calls from Angular) and redirects to `/login` for browser navigations, preventing unwanted 302 responses to AJAX calls.

## Possible improvements

- **Logout without `id_token_hint`** — the current `OidcClientInitiatedLogoutSuccessHandler` includes the ID token as an `id_token_hint` query parameter in the redirect to the IdP's `end_session_endpoint`. The ID token is a JWT containing PII (name, email, subject) and is visible in the browser address bar and history. A cleaner alternative is a custom `LogoutSuccessHandler` that redirects to the `end_session_endpoint` using the `client_id` parameter instead (supported by both Keycloak and Spring Authorization Server), which identifies the client without exposing any token data.

## Caveats

- **Client registration is in-memory** — built programmatically at startup from `oauth.providers.*` YAML. No DB seeding is needed for the BFF itself.
- **WebMVC, not WebFlux** — this uses `spring-cloud-starter-gateway-server-webmvc`. Do not introduce reactive types or WebFlux-style configuration.
- **HTTPS is required** — `SameSite=None` is ignored by browsers without the `Secure` flag. The stack uses mkcert certificates. See the root `README.md` for setup instructions.
