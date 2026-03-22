# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

Spring Cloud Gateway (WebMVC) acting as the BFF. It is a confidential OAuth2 client to both the in-house Auth Server and Keycloak IDP, proxies requests to the Resource Server, and stores authenticated sessions in PostgreSQL via Spring Session JDBC.

## Commands

```bash
./mvnw spring-boot:run    # Start the BFF
./mvnw test               # Run tests
./mvnw clean package      # Build JAR
```

## Key Architecture Decisions

- **WebMVC Gateway, not WebFlux** — uses `spring-cloud-starter-gateway-server-webmvc` (blocking, not reactive). This is intentional; keep new filters/config within the WebMVC model.
- **JDBC sessions** — authenticated sessions are persisted in PostgreSQL via `spring-boot-starter-session-jdbc`. Spring Session auto-creates `SPRING_SESSION` / `SPRING_SESSION_ATTRIBUTES` tables.
- **Confidential OAuth2 client** — the BFF holds client credentials and exchanges the authorization code server-side; the Angular/Ionic frontends never see tokens.

## Current State (Scaffold)

All behavior is dependency-driven via Spring Boot auto-configuration. Nothing is implemented yet beyond the `@SpringBootApplication` main class:

- **No gateway routes** — `application.yaml` only sets `spring.application.name`. Routes, OAuth2 client registration, datasource, and session config all need to be added.
- **No security config** — no `SecurityFilterChain` bean exists yet.
- **No Flyway migrations** — `src/main/resources/db/migration/` exists but is empty.

When implementing, the key things to add are:
1. `application.yaml` — datasource, `spring.security.oauth2.client.*`, `spring.cloud.gateway.routes`, `spring.session.store-type: jdbc`
2. `SecurityConfig` — `SecurityFilterChain` bean for login/logout and route protection
3. Gateway route/filter config — token relay to downstream Resource Server
