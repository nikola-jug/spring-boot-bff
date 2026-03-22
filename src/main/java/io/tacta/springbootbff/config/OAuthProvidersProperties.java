package io.tacta.springbootbff.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

@Data
@ConfigurationProperties(prefix = "oauth")
public class OAuthProvidersProperties {

    private Map<String, ProviderProperties> providers = new LinkedHashMap<>();

    @Data
    public static class ProviderProperties {
        private String clientId;
        private String clientSecret;
        private String issuerUri;
        private Set<String> scopes;
    }
}
