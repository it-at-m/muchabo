package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

class ChatbotToolAssignmentIntegrationTest extends ChatbotConfigTestSupport {
    private static final long DELETE_LOCK_KEY = 492021L;

    @Autowired
    private DataSource dataSource;

    @Test
    void givenSharedToolAssignments_thenUpdatingOneLeavesTheOtherAndCatalogueUnchanged() {
        UUID bot = chatbot();
        UUID model = model();
        UUID one = config(bot, model, false, "one");
        UUID two = config(bot, model, false, "two");
        UUID server = server();
        UUID tool = tool(server, "shared");
        UUID target = assignment(one, tool, true);
        UUID other = assignment(two, tool, true);

        client.put().uri("/chatbots/{bot}/configurations/{config}/tools/{id}", bot, one, target)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"active\":false}").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.id").isEqualTo(target.toString()).jsonPath("$.active").isEqualTo(false);
        client.get().uri("/chatbots/{bot}/configurations/{id}", bot, two)
                .header(HttpHeaders.AUTHORIZATION, "Bearer reader").exchange().expectStatus().isOk().expectBody()
                .jsonPath("$.tools[0].id").isEqualTo(other.toString())
                .jsonPath("$.tools[0].toolId").isEqualTo(tool.toString())
                .jsonPath("$.tools[0].serverId").isEqualTo(server.toString())
                .jsonPath("$.tools[0].toolName").isEqualTo("shared")
                .jsonPath("$.tools[0].active").isEqualTo(true);
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, other)).isTrue();
        assertThat(jdbc.queryForObject("SELECT name FROM mcp_tool WHERE id = ?", String.class, tool)).isEqualTo("shared");
        assertThat(jdbc.queryForObject("SELECT name FROM mcp_server WHERE id = ?", String.class, server)).isEqualTo("server");
    }

    private int assign(UUID bot, UUID config, UUID tool) {
        return client.post().uri("/chatbots/{bot}/configurations/{config}/tools", bot, config)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").contentType(MediaType.APPLICATION_JSON)
                .body("{\"toolId\":\"" + tool + "\"}").exchange().returnResult(Void.class).getStatus().value();
    }

    private void race(Callable<Integer> first, Callable<Integer> second, java.util.function.BiConsumer<Integer, Integer> verify) throws Exception {
        CyclicBarrier barrier = new CyclicBarrier(2);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var a = executor.submit(() -> {
                barrier.await();
                return first.call();
            });
            var b = executor.submit(() -> {
                barrier.await();
                return second.call();
            });
            verify.accept(a.get(30, TimeUnit.SECONDS), b.get(30, TimeUnit.SECONDS));
        }
    }

    @Test
    void givenAssignmentsAcrossConfigurations_thenKeepThemIsolated() {
        UUID bot = chatbot();
        UUID model = model();
        UUID one = config(bot, model, false, "one");
        UUID two = config(bot, model, false, "two");
        UUID tool = tool(server(), "shared");
        UUID oneAssignment = assignment(one, tool, false);
        UUID twoAssignment = assignment(two, tool, true);
        client.get().uri("/chatbots/{bot}/configurations/{id}", bot, one).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.tools[0].active").isEqualTo(false);
        client.delete().uri("/chatbots/{bot}/configurations/{config}/tools/{id}", bot, one, oneAssignment)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().expectStatus().isNoContent();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, twoAssignment)).isTrue();
        client.get().uri("/chatbots/{bot}/configurations/{id}", bot, one).header(HttpHeaders.AUTHORIZATION, "Bearer reader")
                .exchange().expectStatus().isOk().expectBody().jsonPath("$.tools.length()").isEqualTo(0);
    }

    @Test
    void givenConcurrentDuplicateAssignments_thenReturnSuccessAndConflict() throws Exception {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        race(() -> assign(bot, config, tool), () -> assign(bot, config, tool),
                (a, b) -> assertThat(java.util.Set.of(a, b)).containsExactlyInAnyOrder(201, 409));
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool WHERE chatbot_config_id = ?", Integer.class, config)).isEqualTo(1);
    }

    @Test
    void givenAssignmentAndConfigurationDeletion_thenLeaveNoOrphan() throws Exception {
        UUID bot = chatbot();
        UUID config = config(bot, model(), false, "prompt");
        UUID tool = tool(server(), "tool");
        race(() -> assign(bot, config, tool), () -> client.delete().uri("/chatbots/{bot}/configurations/{config}", bot, config)
                .header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().returnResult(Void.class).getStatus().value(), (a, b) -> {
                    assertThat(a).isIn(201, 404);
                    assertThat(b).isEqualTo(204);
                });
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool WHERE chatbot_config_id = ?", Integer.class, config)).isZero();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcp_tool WHERE id = ?", Integer.class, tool)).isEqualTo(1);
    }

    @Test
    void givenFailedDeletionAndConcurrentAssignment_thenRollbackAndPreserveRecords() throws Exception {
        UUID bot = chatbot();
        UUID model = model();
        UUID target = config(bot, model, false, "target");
        UUID unrelated = config(bot, model, false, "unrelated");
        UUID server = server();
        UUID existingTool = tool(server, "existing");
        UUID newTool = tool(server, "new");
        UUID existingAssignment = assignment(target, existingTool, true);
        UUID unrelatedAssignment = assignment(unrelated, existingTool, false);
        jdbc.execute("""
                CREATE FUNCTION reject_concurrent_delete() RETURNS trigger LANGUAGE plpgsql AS $$
                BEGIN
                    PERFORM pg_advisory_xact_lock(492021);
                    RAISE EXCEPTION 'injected delete failure';
                END
                $$
                """);
        jdbc.execute("CREATE TRIGGER reject_concurrent_delete BEFORE DELETE ON chatbot_config FOR EACH ROW "
                + "EXECUTE FUNCTION reject_concurrent_delete()");

        try (Connection gate = dataSource.getConnection(); var executor = Executors.newFixedThreadPool(2)) {
            gate.setAutoCommit(true);
            try (PreparedStatement lock = gate.prepareStatement("SELECT pg_advisory_lock(?)")) {
                lock.setLong(1, DELETE_LOCK_KEY);
                lock.execute();
            }
            try {
                var deletion = executor.submit(() -> client.delete()
                        .uri("/chatbots/{bot}/configurations/{config}", bot, target)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer writer").exchange().returnResult(Void.class).getStatus().value());
                int deletingPid = awaitWaitingDelete(DELETE_LOCK_KEY);
                var adding = executor.submit(() -> assign(bot, target, newTool));
                awaitBlockedBy(deletingPid);
                unlock(gate);
                assertThat(deletion.get(30, TimeUnit.SECONDS)).isEqualTo(500);
                assertThat(adding.get(30, TimeUnit.SECONDS)).isEqualTo(201);
            } finally {
                unlock(gate);
            }
        } finally {
            jdbc.execute("DROP TRIGGER reject_concurrent_delete ON chatbot_config");
            jdbc.execute("DROP FUNCTION reject_concurrent_delete()");
        }

        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_config WHERE id IN (?, ?)", Integer.class, target, unrelated)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, existingAssignment)).isTrue();
        assertThat(jdbc.queryForObject("SELECT is_active FROM chatbot_tool WHERE id = ?", Boolean.class, unrelatedAssignment)).isFalse();
        assertThat(jdbc.queryForObject("SELECT count(*) FROM chatbot_tool WHERE chatbot_config_id = ? AND mcp_tool_id = ?",
                Integer.class, target, newTool)).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcp_tool WHERE mcp_server_id = ?", Integer.class, server)).isEqualTo(2);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM mcp_server WHERE id = ?", Integer.class, server)).isEqualTo(1);
    }

    private static void unlock(Connection connection) throws SQLException {
        try (PreparedStatement unlock = connection.prepareStatement("SELECT pg_advisory_unlock(?)")) {
            unlock.setLong(1, DELETE_LOCK_KEY);
            unlock.execute();
        }
    }

    private int awaitWaitingDelete(final long lockKey) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            var pids = jdbc.queryForList("SELECT pid FROM pg_locks WHERE locktype = 'advisory' AND NOT granted AND objid = ?", Integer.class, lockKey);
            if (!pids.isEmpty()) {
                return pids.getFirst();
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Deletion did not reach the injected failure gate");
    }

    private void awaitBlockedBy(final int deletingPid) throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
        while (System.nanoTime() < deadline) {
            Integer blocked = jdbc.queryForObject("SELECT count(*) FROM pg_stat_activity WHERE ? = ANY(pg_blocking_pids(pid))",
                    Integer.class, deletingPid);
            if (blocked != null && blocked > 0) {
                return;
            }
            Thread.sleep(25);
        }
        throw new AssertionError("Assignment did not block behind the deleting transaction");
    }
}
