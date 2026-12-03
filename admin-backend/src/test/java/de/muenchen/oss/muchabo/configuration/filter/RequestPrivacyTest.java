package de.muenchen.oss.muchabo.configuration.filter;

import static de.muenchen.oss.muchabo.configuration.security.KeycloakPermissionsAuthoritiesConverter.PERMISSION_LIST;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import de.muenchen.oss.muchabo.configuration.filter.nfcconverter.NfcHelper;
import de.muenchen.oss.muchabo.configuration.filter.nfcconverter.NfcRequest;
import de.muenchen.oss.muchabo.configuration.security.KeycloakPermissionsAuthoritiesConverter;
import de.muenchen.oss.muchabo.configuration.security.SecurityProperties;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.LoggerFactory;
import org.springframework.boot.http.client.ClientHttpRequestFactoryBuilder;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.client.RestClient;

@ExtendWith(OutputCaptureExtension.class)
class RequestPrivacyTest {

    private static final String USER_MARKER = "private-user-marker";
    private static final String PROMPT_MARKER = "private-prompt-marker";
    private static final String TOKEN_MARKER = "private-token-marker";
    private static final String COOKIE_MARKER = "private-cookie-marker";
    private static final String PERMISSION_MARKER = "private-permission-marker";

    @Test
    void givenRequestLoggingEnabled_thenUsernameIsNotLogged(final CapturedOutput output) throws Exception {
        final SecurityProperties properties = new SecurityProperties();
        properties.setLoggingMode(RequestResponseLoggingFilter.LoggingMode.ALL);
        final var filter = new RequestResponseLoggingFilter(properties);
        final var request = new MockHttpServletRequest("POST", "/chatbots/" + USER_MARKER);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(USER_MARKER, null, List.of()));
        try {
            filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        } finally {
            SecurityContextHolder.clearContext();
        }

        assertThat(output.getAll()).doesNotContain(USER_MARKER);
    }

    @Test
    void givenNfcConversionAtDebug_thenRequestDataIsNotLogged(final CapturedOutput output) throws Exception {
        final Logger logger = (Logger) LoggerFactory.getLogger(NfcHelper.class);
        final Level original = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        try {
            final var request = new MockHttpServletRequest("POST", "/chatbots");
            request.addHeader("Authorization", "Bearer " + TOKEN_MARKER);
            request.setCookies(new Cookie("session", COOKIE_MARKER));
            request.setContent(("{\"prompt\":\"" + PROMPT_MARKER + "\"}").getBytes(StandardCharsets.UTF_8));
            final var wrapped = new NfcRequest(request);
            wrapped.getHeader("Authorization");
            wrapped.getCookies();
            wrapped.getInputStream().readAllBytes();
        } finally {
            logger.setLevel(original);
        }

        assertThat(output.getAll()).doesNotContain(PROMPT_MARKER, TOKEN_MARKER, COOKIE_MARKER);
    }

    @Test
    void givenPermissionsAtDebug_thenSubjectAndResponseAreNotLogged(final CapturedOutput output) {
        final Logger logger = (Logger) LoggerFactory.getLogger(KeycloakPermissionsAuthoritiesConverter.class);
        final Level original = logger.getLevel();
        logger.setLevel(Level.DEBUG);
        try {
            final SecurityProperties properties = new SecurityProperties();
            properties.setClientId("test-client");
            properties.setPermissionsUri("https://example.invalid/permissions");
            final RestClient.Builder builder = mock(RestClient.Builder.class);
            final RestClient client = mock(RestClient.class);
            final RestClient.RequestBodyUriSpec uriSpec = mock(RestClient.RequestBodyUriSpec.class);
            final RestClient.RequestBodySpec bodySpec = mock(RestClient.RequestBodySpec.class);
            final RestClient.ResponseSpec responseSpec = mock(RestClient.ResponseSpec.class);
            when(builder.requestFactory(any(ClientHttpRequestFactory.class))).thenReturn(builder);
            when(builder.build()).thenReturn(client);
            when(client.post()).thenReturn(uriSpec);
            when(uriSpec.uri(properties.getPermissionsUri())).thenReturn(bodySpec);
            when(bodySpec.body(anyMap())).thenReturn(bodySpec);
            when(bodySpec.headers(any())).thenReturn(bodySpec);
            when(bodySpec.retrieve()).thenReturn(responseSpec);
            when(responseSpec.body(PERMISSION_LIST)).thenReturn(List.of(Map.of("rsname", PERMISSION_MARKER)));
            final var converter = new KeycloakPermissionsAuthoritiesConverter(properties, builder, ClientHttpRequestFactoryBuilder.simple());
            final Jwt jwt = Jwt.withTokenValue(TOKEN_MARKER).header("alg", "none").subject(USER_MARKER).build();

            converter.convert(jwt);
        } finally {
            logger.setLevel(original);
        }

        assertThat(output.getAll()).doesNotContain(USER_MARKER, TOKEN_MARKER, PERMISSION_MARKER);
    }
}
