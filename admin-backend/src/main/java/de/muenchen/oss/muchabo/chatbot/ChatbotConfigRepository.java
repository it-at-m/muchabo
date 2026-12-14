package de.muenchen.oss.muchabo.chatbot;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChatbotConfigRepository extends JpaRepository<ChatbotConfig, UUID> {
    Optional<ChatbotConfig> findByIdAndChatbotId(UUID id, UUID chatbotId);

    Optional<ChatbotConfig> findByChatbotIdAndActiveTrue(UUID chatbotId);

    List<ChatbotConfig> findByChatbotIdOrderByCreatedAtAscIdAsc(UUID chatbotId);
}
