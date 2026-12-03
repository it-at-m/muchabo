package de.muenchen.oss.muchabo.chatbot;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/// Persists and retrieves chatbot identities.
public interface ChatbotRepository extends JpaRepository<Chatbot, UUID> {
}
