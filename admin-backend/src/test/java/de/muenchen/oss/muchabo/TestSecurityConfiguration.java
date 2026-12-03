package de.muenchen.oss.muchabo;

import de.muenchen.oss.muchabo.configuration.security.SecurityProperties;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.mockito.Mockito;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.BadJwtException;

/// Configures a mocked [JwtDecoder] as Spring bean to test authorization via roles.
///
/// When an Authorization header is provided in the request, the Bearer value is mapped to an
/// equivalent role if registered in [TestSecurityConfiguration#MOCKED_ROLES].
///
/// e.g. `Authorization: "Bearer reader"` -> Role reader
@TestConfiguration
@RequiredArgsConstructor
public class TestSecurityConfiguration {

    private final SecurityProperties securityProperties;

    private static final List<String> MOCKED_ROLES = List.of("reader", "writer", "no-role");

    @Bean
    public JwtDecoder mockedJwtDecoder() {
        return Mockito.mock(JwtDecoder.class, invocation -> {
            final String token = invocation.getArgument(0);
            if (!MOCKED_ROLES.contains(token)) {
                throw new BadJwtException("Invalid test token");
            }
            return jwtWithRole(token);
        });
    }

    private Jwt jwtWithRole(String role) {
        return Jwt.withTokenValue(role)
                .header("alg", "none")
                .claim(
                        "resource_access",
                        Map.of(
                                securityProperties.getClientId(),
                                Map.of("roles", "no-role".equals(role) ? List.of() : List.of(role))))
                .build();
    }

}
