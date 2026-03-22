# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Spring Cloud Gateway (WebMVC) acting as the BFF. It is a confidential OAuth2 client to both the in-house Auth Server and Keycloak IDP, proxies requests to the Resource Server, and stores authenticated sessions in PostgreSQL via Spring Session JDBC.

## Commands

```bash
./mvnw spring-boot:run    # Start the BFF (web profile: -Dspring.profiles.active=web)
./mvnw test               # Run tests
./mvnw clean package      # Build JAR (required before docker compose build)
docker compose build      # Build Docker image
docker compose up -d spring-boot-web-bff    # Start web BFF container
docker compose up -d spring-boot-mobile-bff # Start mobile BFF container
```

## Key Architecture Decisions

- **WebMVC Gateway, not WebFlux** — uses `spring-cloud-starter-gateway-server-webmvc` (blocking, not reactive). Keep new filters/config within the WebMVC model.
- **JDBC sessions** — Spring Session JDBC persists sessions in PostgreSQL. Flyway owns the schema (`SPRING_SESSION`/`SPRING_SESSION_ATTRIBUTES` tables). Two profiles: `web` schema and `mobile` schema.
- **Confidential OAuth2 client** — holds credentials for both Auth Server and Keycloak; exchanges authorization codes server-side. Frontends never see tokens, only the session cookie.
- **PKCE** — enabled globally via `DefaultOAuth2AuthorizationRequestResolver` with `OAuth2AuthorizationRequestCustomizers.withPkce()`. Applied to all providers (harmless for Keycloak, required for Auth Server which has `requireProofKey=true`).
- **Two profiles** — `web` (port 8080, `web` DB schema) and `mobile` (port 8082, `mobile` DB schema). Same codebase, different `application-{profile}.yaml`.
- **Gateway routes** — `/payments/**` and `/profile/**` proxied to the resource server with `TokenRelay=` filter.

## Session Cookie — SameSite (IMPORTANT)

The Angular/Ionic frontends are on a **different domain** from the BFF (e.g., `localhost:4200` vs `spring-boot-web-bff:8080`). This requires:

- `SameSite=None; Secure` on the session cookie — configured via `DefaultCookieSerializer` bean in `BffConfiguration`
- **HTTPS is required** — Chrome ignores `SameSite=None` without `Secure`. Without HTTPS, Chrome rejects the cookie entirely, causing `ERR_TOO_MANY_REDIRECTS` in the OAuth2 flow (the BFF can't find its session/state on the callback).
- **`setUseSecureCookie(false)` is a placeholder** — must be changed to `true` once HTTPS is configured for local dev (use `mkcert` to create locally-trusted certs).

**Next step before this works**: Set up HTTPS on the BFF for local dev.

## Security Configuration

- `SecurityConfiguration` — `SecurityFilterChain` with PKCE resolver, CORS (allowed origin from `bff.ui-origin`), custom `AuthenticationEntryPoint` (returns 401 for JSON requests, redirects to `/login` for browser navigations), `oauth2Login` with `defaultSuccessUrl(uiBaseUrl, true)`.
- After login, redirects to `bff.ui-base-url` (e.g., `http://localhost:4200/profile`).
- CORS configured for `bff.ui-origin` with `allowCredentials=true`.

## Configuration Properties

- `bff.ui-base-url` — Angular app URL to redirect to after login (includes path, e.g., `http://localhost:4200/profile`)
- `bff.ui-origin` — Angular app origin for CORS (e.g., `http://localhost:4200`)
- `oauth.providers.{key}.{issuerUri,clientId,clientSecret,scopes}` — one entry per IdP; map key is the Spring OAuth2 `registrationId`

## Client Registration (BffConfiguration)

Built programmatically from `OAuthProvidersProperties` via `ClientRegistrations.fromOidcIssuerLocation()`. The `InMemoryClientRegistrationRepository` is registered as a bean; no `spring.security.oauth2.client.*` YAML needed.
