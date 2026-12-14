package de.muenchen.oss.muchabo.mcp;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface McpToolRepository extends JpaRepository<McpTool, UUID> {
}
