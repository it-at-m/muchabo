package de.muenchen.oss.muchabo.configuration.security;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;

class NoSecurityConfigurationTest {

    @Test
    void givenNoLocalOrTestProfile_thenDevelopmentChainIsRejected() {
        final MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("no-security");
        environment.setProperty("server.address", "127.0.0.1");

        assertThatThrownBy(() -> new NoSecurityConfiguration(environment).localDevelopmentFilterChain(mock(HttpSecurity.class)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void givenNonLoopbackBinding_thenDevelopmentChainIsRejected() {
        final MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("local", "no-security");
        environment.setProperty("server.address", "0.0.0.0");

        assertThatThrownBy(() -> new NoSecurityConfiguration(environment).localDevelopmentFilterChain(mock(HttpSecurity.class)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void givenPermissionsProfile_thenDevelopmentChainIsRejected() {
        final MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("local", "no-security", "keycloak-permissions");
        environment.setProperty("server.address", "127.0.0.1");

        assertThatThrownBy(() -> new NoSecurityConfiguration(environment).localDevelopmentFilterChain(mock(HttpSecurity.class)))
                .isInstanceOf(IllegalStateException.class);
    }
}
