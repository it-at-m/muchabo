package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.TransactionSystemException;

class ActiveConfigurationTransactionFailureTest extends ChatbotConfigTestSupport {
    @MockitoSpyBean(name = "transactionManager")
    private PlatformTransactionManager transactionManager;

    @Test
    void givenTransactionStartFailure_thenReturnSafeRetrievalErrorAfterAuthorization() {
        UUID bot = chatbot();
        config(bot, model(), true, "protected prompt");
        doThrow(new CannotCreateTransactionException("sensitive database details"))
                .when(transactionManager).getTransaction(any());
        client.get().uri("/chatbots/{bot}/configuration", bot).exchange().expectStatus().isUnauthorized();
        client.get().uri("/chatbots/{bot}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer unprivileged")
                .exchange().expectStatus().isForbidden();
        assertSafeFailure(bot);
    }

    @Test
    void givenTransactionCompletionFailure_thenReturnSafeRetrievalError() {
        UUID bot = chatbot();
        config(bot, model(), true, "protected prompt");
        doAnswer(invocation -> {
            boolean outermost = invocation.getArgument(0, TransactionStatus.class).isNewTransaction();
            invocation.callRealMethod();
            if (outermost) {
                throw new TransactionSystemException("sensitive database details");
            }
            return null;
        }).when(transactionManager).commit(any());
        assertSafeFailure(bot);
    }

    private void assertSafeFailure(final UUID bot) {
        client.get().uri("/chatbots/{bot}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().is5xxServerError().expectBody(String.class)
                .value(body -> assertThat(body).contains("CONFIGURATION_RETRIEVAL_FAILED")
                        .doesNotContain("protected prompt", "sensitive database details"));
    }
}
