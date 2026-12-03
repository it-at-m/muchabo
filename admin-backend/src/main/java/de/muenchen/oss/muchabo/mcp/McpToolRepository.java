package de.muenchen.oss.muchabo.mcp;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/// Retrieves MCP tools without modifying them.
public interface McpToolRepository extends JpaRepository<McpTool, UUID> {
}
