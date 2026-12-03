package de.muenchen.oss.muchabo.configuration.security;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.NonNull;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.AndRequestMatcher;
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;

/// Provides an isolated local administrator for development without an identity provider.
@Configuration
@Profile("no-security")
@RequiredArgsConstructor
public class NoSecurityConfiguration {

    private final Environment environment;

    /// Restricts the development security chain to explicitly local or test profiles.
    @Bean
    public SecurityFilterChain localDevelopmentFilterChain(final HttpSecurity http) throws Exception {
        if (!environment.acceptsProfiles(Profiles.of("local", "test"))
                || environment.acceptsProfiles(Profiles.of("keycloak-permissions"))
                || !"127.0.0.1".equals(environment.getProperty("server.address"))) {
            throw new IllegalStateException("The no-security profile requires local/test mode and loopback binding");
        }
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers(new AndRequestMatcher(new DispatcherTypeRequestMatcher(DispatcherType.ERROR),
                        PathPatternRequestMatcher.withDefaults().matcher("/error"))).permitAll()
                .anyRequest().authenticated())
                .addFilterBefore(new OncePerRequestFilter() {
                    @Override
                    protected void doFilterInternal(final @NonNull HttpServletRequest request,
                            final @NonNull HttpServletResponse response, final @NonNull FilterChain chain)
                            throws ServletException, IOException {
                        SecurityContextHolder.getContext().setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                                "local-administrator", null, List.of(new SimpleGrantedAuthority("ROLE_writer"))));
                        chain.doFilter(request, response);
                    }
                }, AnonymousAuthenticationFilter.class);
        return http.build();
    }
}
