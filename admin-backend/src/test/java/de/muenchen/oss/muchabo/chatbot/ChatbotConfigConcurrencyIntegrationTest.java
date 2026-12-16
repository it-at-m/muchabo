package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ChatbotConfigConcurrencyIntegrationTest extends ChatbotConfigTestSupport {
    private static final long ADVISORY_LOCK_ID = 860012345678901234L;

    @Autowired
    private DataSource dataSource;

    private int activate(UUID bot, UUID config) {
        return client.put().uri("/chatbots/{bot}/configurations/{id}/activation", bot, config)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().returnResult(Void.class).getStatus().value();
    }

    private int delete(UUID bot, UUID config) {
        return client.delete().uri("/chatbots/{bot}/configurations/{id}", bot, config)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().returnResult(Void.class).getStatus().value();
    }

    private int update(UUID bot, UUID config, UUID model) {
        String body = "{\"modelId\":\"" + model + "\",\"prompt\":\"edited\",\"temperature\":0.5,\"version\":\"v1\"}";
        return client.put().uri("/chatbots/{bot}/configurations/{id}", bot, config)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body(body).exchange().returnResult(Void.class).getStatus().value();
    }

    private void withContendedActivation(UUID bot, UUID target, Callable<Integer> contender,
            BiConsumer<Integer, Integer> verify) throws Exception {
        jdbc.execute(
                "CREATE FUNCTION wait_for_activation() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.is_active AND NOT OLD.is_active THEN PERFORM pg_advisory_xact_lock("
                        + ADVISORY_LOCK_ID + "); END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER wait_for_activation BEFORE UPDATE ON chatbot_config FOR EACH ROW EXECUTE FUNCTION wait_for_activation()");

        try (Connection lockConnection = dataSource.getConnection(); var executor = Executors.newFixedThreadPool(2)) {
            lockConnection.setAutoCommit(true);
            try (PreparedStatement lock = lockConnection.prepareStatement("SELECT pg_advisory_lock(?)")) {
                lock.setLong(1, ADVISORY_LOCK_ID);
                lock.execute();
            }

            Future<Integer> activation = executor.submit(() -> activate(bot, target));
            Future<Integer> competingRequest = null;
            try {
                awaitDatabaseCondition(this::activationIsPaused, "The activation did not reach its synchronization point");
                competingRequest = executor.submit(contender);
                awaitDatabaseCondition(this::requestIsBlockedByActivation,
                        "The competing request did not contend on the chatbot lock");
            } finally {
                try (PreparedStatement unlock = lockConnection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
                    unlock.setLong(1, ADVISORY_LOCK_ID);
                    unlock.execute();
                }
            }

            verify.accept(activation.get(30, TimeUnit.SECONDS), competingRequest.get(30, TimeUnit.SECONDS));
        } finally {
            jdbc.execute("DROP TRIGGER wait_for_activation ON chatbot_config");
            jdbc.execute("DROP FUNCTION wait_for_activation()");
        }
    }

    private boolean activationIsPaused() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE datname = current_database() "
                        + "AND wait_event = 'advisory')",
                Boolean.class));
    }

    private boolean requestIsBlockedByActivation() {
        return Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM pg_stat_activity AS waiting "
                        + "CROSS JOIN LATERAL unnest(pg_blocking_pids(waiting.pid)) AS blocker(pid) "
                        + "JOIN pg_stat_activity AS blocking ON blocking.pid = blocker.pid "
                        + "WHERE waiting.datname = current_database() AND waiting.wait_event_type = 'Lock' "
                        + "AND blocking.wait_event = 'advisory')",
                Boolean.class));
    }

    private static void awaitDatabaseCondition(BooleanSupplier condition, String message) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(10);
        }
        assertThat(condition.getAsBoolean()).as(message).isTrue();
    }

    @Test
    void givenConcurrentActivations_thenKeepExactlyOneSelected() throws Exception {
        UUID bot = chatbot();
        UUID model = model();
        UUID first = config(bot, model, false, "first");
        UUID second = config(bot, model, false, "second");
        withContendedActivation(bot, first, () -> activate(bot, second), (a, b) -> {
            assertThat(a).isEqualTo(200);
            assertThat(b).isEqualTo(200);
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE chatbot_id = ? AND is_active", Integer.class, bot)).isEqualTo(1);
        String activeId = jdbc.queryForObject("SELECT id::text FROM chatbot_config WHERE chatbot_id = ? AND is_active", String.class, bot);
        client.get().uri("/chatbots/{bot}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(activeId);
    }

    @Test
    void givenActivationAndDeletion_thenNeverDeleteActiveRow() throws Exception {
        UUID bot = chatbot();
        UUID model = model();
        config(bot, model, true, "first");
        UUID target = config(bot, model, false, "second");
        withContendedActivation(bot, target, () -> delete(bot, target), (activation, deletion) -> {
            assertThat(activation).isEqualTo(200);
            assertThat(deletion).isEqualTo(409);
        });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE chatbot_id = ? AND is_active", Integer.class, bot)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, target)).isTrue();
        client.get().uri("/chatbots/{bot}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(target.toString());
    }

    @Test
    void givenActivationAndEdit_thenPreserveSelectionAndEditedFields() throws Exception {
        UUID bot = chatbot();
        UUID model = model();
        UUID first = config(bot, model, true, "first");
        UUID second = config(bot, model, false, "second");
        withContendedActivation(bot, second, () -> update(bot, first, model), (activation, edit) -> {
            assertThat(activation).isEqualTo(200);
            assertThat(edit).isEqualTo(200);
        });
        assertThat(jdbc.queryForObject("SELECT prompt FROM chatbot_config WHERE id = ?", String.class, first)).isEqualTo("edited");
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, first)).isFalse();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, second)).isTrue();
        client.get().uri("/chatbots/{bot}/configuration", bot).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.id").isEqualTo(second.toString());
    }

    @Test
    void givenFailedActivation_thenRollBackPreviousDeactivation() {
        UUID bot = chatbot();
        UUID model = model();
        UUID previous = config(bot, model, true, "old");
        UUID target = config(bot, model, false, "new");
        jdbc.execute(
                "CREATE FUNCTION reject_activation() RETURNS trigger LANGUAGE plpgsql AS $$ BEGIN IF NEW.is_active AND NOT OLD.is_active THEN RAISE EXCEPTION 'injected failure'; END IF; RETURN NEW; END $$");
        jdbc.execute("CREATE TRIGGER reject_activation BEFORE UPDATE ON chatbot_config FOR EACH ROW EXECUTE FUNCTION reject_activation()");
        try {
            assertThat(activate(bot, target)).isEqualTo(500);
            assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, previous)).isTrue();
            assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_config WHERE id = ?", Boolean.class, target)).isFalse();
        } finally {
            jdbc.execute("DROP TRIGGER reject_activation ON chatbot_config");
            jdbc.execute("DROP FUNCTION reject_activation()");
        }
    }
}
