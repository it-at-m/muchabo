package de.muenchen.oss.muchabo.chatbot;

import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/// Persists chatbot configurations and retrieves all configurations for a chatbot.
public interface ChatbotConfigRepository extends JpaRepository<ChatbotConfig, UUID> {

    /// Returns configurations without inferring an active or latest version.
    List<ChatbotConfig> findByChatbotId(UUID chatbotId);
}
