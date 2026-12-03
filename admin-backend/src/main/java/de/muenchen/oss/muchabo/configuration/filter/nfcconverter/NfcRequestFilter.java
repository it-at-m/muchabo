package de.muenchen.oss.muchabo.configuration.filter.nfcconverter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.boot.web.servlet.FilterRegistration;
import org.springframework.http.HttpMethod;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/// Spring filter that performs an NFC normalization of all _safe textual_ content.
///
/// **Please note:**
///
/// - All data streams associated with multipart requests are not normalized according to NFC. The
///   reason for this is that binary data streams are transferred here and these are generally not
///   simple text. If necessary or useful, the application logic or a suitable library can or must
///   carry out NFC normalization.
/// - NFC normalization can only be performed at the character level and the conversion of binary
///   data streams requires knowledge of the data format, which implies knowledge of the charset
///   used.
///
/// @see java.text.Normalizer
/// @see HttpServletRequest#getPart(String)
/// @see HttpServletRequest#getParts()
@Component
@FilterRegistration(urlPatterns = "/*")
@Slf4j
public class NfcRequestFilter extends OncePerRequestFilter {

    private static final Set<String> CONTENT_TYPES = new HashSet<>(Arrays.asList("text/plain", "application/json", "text/html"));
    private static final RequestMatcher CHATBOT_CREATION = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.POST, "/chatbots");

    @Override
    protected void doFilterInternal(final HttpServletRequest request, @NonNull final HttpServletResponse response, @NonNull final FilterChain filterChain)
            throws ServletException, IOException {

        log.debug("Request-Type={}", request.getClass().getName());

        final String contentType = request.getContentType();
        if (contentType != null && CONTENT_TYPES.stream().anyMatch(contentType::startsWith)) {
            log.debug("Processing textual request.");
            filterChain.doFilter(new NfcRequest(request, !CHATBOT_CREATION.matches(request)), response);
        } else {
            log.debug("Skipping normalization for non-textual request.");
            filterChain.doFilter(request, response);
        }
    }

}
