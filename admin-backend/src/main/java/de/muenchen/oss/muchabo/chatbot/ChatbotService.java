package de.muenchen.oss.muchabo.chatbot;

import de.muenchen.oss.muchabo.chatbot.dto.BotSpecificationDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotCreateRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotMapper;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotResponseDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolRequestDTO;
import de.muenchen.oss.muchabo.common.NotFoundException;
import de.muenchen.oss.muchabo.mcp.ChatbotTool;
import de.muenchen.oss.muchabo.mcp.McpTool;
import de.muenchen.oss.muchabo.mcp.McpToolRepository;
import de.muenchen.oss.muchabo.model.Model;
import de.muenchen.oss.muchabo.model.ModelRepository;
import de.muenchen.oss.muchabo.security.Authorities;
import jakarta.persistence.EntityManager;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Validator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/// Creates and retrieves administrative chatbot configurations.
@Service
@RequiredArgsConstructor
public class ChatbotService {

    private final ChatbotRepository chatbotRepository;
    private final ChatbotConfigRepository configRepository;
    private final ModelRepository modelRepository;
    private final McpToolRepository toolRepository;
    private final ChatbotMapper mapper;
    private final Validator validator;
    private final EntityManager entityManager;

    /// Creates a chatbot and its initial configuration as one transaction.
    @PreAuthorize(Authorities.CHATBOT_CREATE)
    @Transactional
    public ChatbotResponseDTO create(final ChatbotCreateRequestDTO request) {
        final Model model = modelRepository.findById(request.configuration().getModelId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "configuration.modelId"));
        final Chatbot chatbot = mapper.toChatbot(request);
        final ChatbotConfig config = mapper.toChatbotConfig(request.configuration());
        config.setModel(model);
        for (final ChatbotToolRequestDTO requested : request.configuration().getTools()) {
            final McpTool tool = toolRepository.findById(requested.getToolId())
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "configuration.tools"));
            final ChatbotTool assignment = new ChatbotTool();
            assignment.setChatbotConfig(config);
            assignment.setMcpTool(tool);
            assignment.setActive(requested.getActive());
            config.getChatbotTools().add(assignment);
        }
        final Chatbot savedChatbot = chatbotRepository.saveAndFlush(chatbot);
        config.setChatbot(savedChatbot);
        final ChatbotConfig saved = configRepository.saveAndFlush(config);
        // Refresh the generated timestamp so the creation result matches later database reads.
        entityManager.refresh(saved);
        return mapper.toResponse(savedChatbot, List.of(validatedSpecification(saved)));
    }

    private BotSpecificationDTO validatedSpecification(final ChatbotConfig config) {
        final BotSpecificationDTO specification = mapper.toBotSpecification(config);
        final Set<ConstraintViolation<BotSpecificationDTO>> violations = validator.validate(specification);
        if (!violations.isEmpty()) {
            throw new ConstraintViolationException("Invalid configuration", violations);
        }
        return specification;
    }

    /// Retrieves a chatbot and every recorded configuration without selecting a version.
    @PreAuthorize(Authorities.CHATBOT_GET)
    @Transactional(readOnly = true)
    public ChatbotResponseDTO get(final UUID id) {
        final Chatbot chatbot = chatbotRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("Chatbot not found"));
        final List<BotSpecificationDTO> configurations = configRepository.findByChatbotId(id).stream()
                .map(this::validatedSpecification).toList();
        return mapper.toResponse(chatbot, configurations);
    }
}
