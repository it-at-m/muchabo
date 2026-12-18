package de.muenchen.oss.muchabo.mcp;

import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatbotToolRepository extends JpaRepository<ChatbotTool, UUID> {
    Optional<ChatbotTool> findByIdAndChatbotConfigId(UUID id, UUID configId);

    boolean existsByChatbotConfigIdAndMcpToolId(UUID configId, UUID toolId);
}
