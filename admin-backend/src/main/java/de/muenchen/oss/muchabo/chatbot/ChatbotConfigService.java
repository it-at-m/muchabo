package de.muenchen.oss.muchabo.chatbot;

import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ConfigurationException;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.ErrorCode;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfigExceptionHandler.InputProblem;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigResponseDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigResponseDTO.ModelDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigSummaryDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolCreateRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolResponseDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolUpdateRequestDTO;
import de.muenchen.oss.muchabo.mcp.ChatbotTool;
import de.muenchen.oss.muchabo.mcp.ChatbotToolRepository;
import de.muenchen.oss.muchabo.mcp.McpTool;
import de.muenchen.oss.muchabo.mcp.McpToolRepository;
import de.muenchen.oss.muchabo.model.Model;
import de.muenchen.oss.muchabo.model.ModelRepository;
import de.muenchen.oss.muchabo.security.Authorities;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.InvalidMediaTypeException;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.HttpMediaTypeNotSupportedException;

@Service
@RequiredArgsConstructor
public class ChatbotConfigService {
    private final ChatbotRepository chatbots;
    private final ChatbotConfigRepository configurations;
    private final ModelRepository models;
    private final McpToolRepository tools;
    private final ChatbotToolRepository assignments;

    @PreAuthorize(Authorities.CHATBOT_CONFIG_READ)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ChatbotConfigResponseDTO getActive(final UUID chatbotId) {
        try {
            if (!chatbots.existsById(chatbotId)) {
                throw new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND);
            }
            final ChatbotConfig config = configurations.findByChatbotIdAndActiveTrue(chatbotId)
                    .orElseThrow(() -> new ConfigurationException(ErrorCode.ACTIVE_CONFIGURATION_NOT_FOUND));
            return toDetail(config);
        } catch (ConfigurationException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw new ConfigurationException(ErrorCode.CONFIGURATION_RETRIEVAL_FAILED, exception);
        }
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_READ)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<ChatbotConfigSummaryDTO> list(final UUID chatbotId) {
        requireChatbot(chatbotId);
        return configurations.findByChatbotIdOrderByCreatedAtAscIdAsc(chatbotId).stream()
                .map(config -> new ChatbotConfigSummaryDTO(config.getId(), config.getVersion(), config.getCreatedAt().withOffsetSameInstant(ZoneOffset.UTC),
                        config.isActive()))
                .toList();
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_READ)
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public ChatbotConfigResponseDTO getDetail(final UUID chatbotId, final UUID configId) {
        requireChatbot(chatbotId);
        return toDetail(requireConfig(chatbotId, configId));
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public ChatbotConfigResponseDTO create(final UUID chatbotId, final String body) {
        final Chatbot chatbot = requireChatbot(chatbotId);
        final ChatbotConfigRequestDTO request = ChatbotConfigRequestDTO.parse(ChatbotConfigRequestDTO.readTree(body));
        final Model model = requireModel(request.modelId());
        final ChatbotConfig config = new ChatbotConfig();
        config.setChatbot(chatbot);
        apply(config, request, model);
        return toDetail(configurations.saveAndFlush(config));
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public ChatbotConfigResponseDTO update(final UUID chatbotId, final UUID configId, final String body) {
        chatbots.findByIdForUpdate(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
        final ChatbotConfig config = requireConfig(chatbotId, configId);
        final ChatbotConfigRequestDTO request = ChatbotConfigRequestDTO.parse(ChatbotConfigRequestDTO.readTree(body));
        apply(config, request, requireModel(request.modelId()));
        configurations.flush();
        return toDetail(config);
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public ChatbotConfigResponseDTO activate(final UUID chatbotId, final UUID configId) {
        chatbots.findByIdForUpdate(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
        final ChatbotConfig target = requireConfig(chatbotId, configId);
        if (!target.isActive()) {
            configurations.findByChatbotIdAndActiveTrue(chatbotId).ifPresent(previous -> {
                previous.setActive(false);
                configurations.flush();
            });
            target.setActive(true);
            configurations.flush();
        }
        return toDetail(target);
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public void delete(final UUID chatbotId, final UUID configId) {
        chatbots.findByIdForUpdate(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
        final ChatbotConfig config = requireConfig(chatbotId, configId);
        if (config.isActive()) {
            throw new ConfigurationException(ErrorCode.ACTIVE_CONFIGURATION_DELETE_FORBIDDEN);
        }
        configurations.delete(config);
        configurations.flush();
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public ChatbotToolResponseDTO assignTool(final UUID chatbotId, final UUID configId, final String contentType, final String body)
            throws HttpMediaTypeNotSupportedException {
        chatbots.findByIdForUpdate(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
        final ChatbotConfig config = requireConfig(chatbotId, configId);
        requireJsonContentType(contentType);
        final UUID toolId = ChatbotToolCreateRequestDTO.parse(ChatbotConfigRequestDTO.readTree(body)).toolId();
        final McpTool tool = tools.findById(toolId).orElseThrow(() -> new ConfigurationException(ErrorCode.TOOL_NOT_FOUND));
        if (assignments.existsByChatbotConfigIdAndMcpToolId(configId, toolId)) {
            throw new ConfigurationException(ErrorCode.TOOL_ALREADY_ASSIGNED);
        }
        final ChatbotTool assignment = new ChatbotTool();
        assignment.setChatbotConfig(config);
        assignment.setMcpTool(tool);
        try {
            return toTool(assignments.saveAndFlush(assignment));
        } catch (DataIntegrityViolationException exception) {
            if (isAssignmentDuplicate(exception)) {
                throw new ConfigurationException(ErrorCode.TOOL_ALREADY_ASSIGNED, exception);
            }
            throw exception;
        }
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public ChatbotToolResponseDTO updateTool(final UUID chatbotId, final UUID configId, final UUID assignmentId,
            final String contentType, final String body) throws HttpMediaTypeNotSupportedException {
        chatbots.findByIdForUpdate(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
        requireConfig(chatbotId, configId);
        final ChatbotTool assignment = requireAssignment(configId, assignmentId);
        requireJsonContentType(contentType);
        assignment.setActive(ChatbotToolUpdateRequestDTO.parse(ChatbotConfigRequestDTO.readTree(body)).active());
        assignments.flush();
        return toTool(assignment);
    }

    @PreAuthorize(Authorities.CHATBOT_CONFIG_WRITE)
    @Transactional
    public void deleteTool(final UUID chatbotId, final UUID configId, final UUID assignmentId) {
        chatbots.findByIdForUpdate(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
        requireConfig(chatbotId, configId);
        assignments.delete(requireAssignment(configId, assignmentId));
        assignments.flush();
    }

    private ChatbotTool requireAssignment(final UUID configId, final UUID assignmentId) {
        return assignments.findByIdAndChatbotConfigId(assignmentId, configId)
                .orElseThrow(() -> new ConfigurationException(ErrorCode.ASSIGNMENT_NOT_FOUND));
    }

    private void requireJsonContentType(final String contentType) throws HttpMediaTypeNotSupportedException {
        if (contentType == null) {
            return;
        }
        final MediaType mediaType;
        try {
            mediaType = MediaType.parseMediaType(contentType);
        } catch (InvalidMediaTypeException exception) {
            final HttpMediaTypeNotSupportedException unsupported = new HttpMediaTypeNotSupportedException(contentType);
            unsupported.initCause(exception);
            throw unsupported;
        }
        final boolean json = "application".equals(mediaType.getType()) && "json".equals(mediaType.getSubtype())
                || ("application".equals(mediaType.getType()) && mediaType.getSubtype().endsWith("+json"));
        if (!json) {
            throw new HttpMediaTypeNotSupportedException(mediaType, List.of(MediaType.APPLICATION_JSON));
        }
    }

    private boolean isAssignmentDuplicate(final Throwable error) {
        Throwable current = error;
        while (current != null) {
            if (current instanceof ConstraintViolationException constraint
                    && "uq_chatbot_config_tool".equals(constraint.getConstraintName())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    private Chatbot requireChatbot(final UUID chatbotId) {
        return chatbots.findById(chatbotId).orElseThrow(() -> new ConfigurationException(ErrorCode.CHATBOT_NOT_FOUND));
    }

    private ChatbotConfig requireConfig(final UUID chatbotId, final UUID configId) {
        return configurations.findByIdAndChatbotId(configId, chatbotId)
                .orElseThrow(() -> new ConfigurationException(ErrorCode.CONFIGURATION_NOT_FOUND));
    }

    private Model requireModel(final UUID modelId) {
        return models.findById(modelId).orElseThrow(() -> new ConfigurationException(InputProblem.MODEL_ID));
    }

    private void apply(final ChatbotConfig config, final ChatbotConfigRequestDTO request, final Model model) {
        config.setModel(model);
        config.setPrompt(request.prompt());
        config.setTemperature(request.temperature());
        config.setVersion(request.version());
    }

    private ChatbotConfigResponseDTO toDetail(final ChatbotConfig config) {
        if (!Double.isFinite(config.getTemperature())) {
            throw new ConfigurationException(ErrorCode.CONFIGURATION_RETRIEVAL_FAILED);
        }
        return new ChatbotConfigResponseDTO(config.getId(), config.getChatbot().getId(),
                new ModelDTO(config.getModel().getId(), config.getModel().getModelName()), config.getPrompt(),
                config.getTemperature(), config.getVersion(), config.getCreatedAt().withOffsetSameInstant(ZoneOffset.UTC), config.isActive(),
                config.getChatbotTools().stream().map(this::toTool).toList());
    }

    private ChatbotToolResponseDTO toTool(final ChatbotTool assignment) {
        return new ChatbotToolResponseDTO(assignment.getId(), assignment.getMcpTool().getId(),
                assignment.getMcpTool().getName(), assignment.getMcpTool().getMcpServer().getId(), assignment.isActive());
    }
}
