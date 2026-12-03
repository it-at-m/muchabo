package de.muenchen.oss.muchabo.chatbot.dto;

import de.muenchen.oss.muchabo.chatbot.Chatbot;
import de.muenchen.oss.muchabo.chatbot.ChatbotConfig;
import de.muenchen.oss.muchabo.mcp.ChatbotTool;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/// Maps submitted chatbot values while leaving generated fields and associations to persistence.
@Mapper
public interface ChatbotMapper {

    /// Maps the name of a new chatbot without assigning its identifier.
    @Mapping(target = "id", ignore = true)
    Chatbot toChatbot(ChatbotCreateRequestDTO request);

    /// Maps configuration fields without resolving references or assigning generated fields.
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "chatbot", ignore = true)
    @Mapping(target = "model", ignore = true)
    @Mapping(target = "createdAt", ignore = true)
    @Mapping(target = "chatbotTools", ignore = true)
    ChatbotConfig toChatbotConfig(ChatbotConfigurationDTO configuration);

    /// Maps a persisted configuration and its referenced model to the shared specification.
    @Mapping(target = "modelId", source = "model.id")
    @Mapping(target = "modelName", source = "model.modelName")
    @Mapping(target = "tools", source = "chatbotTools")
    BotSpecificationDTO toBotSpecification(ChatbotConfig configuration);

    /// Resolves an assignment to its tool and server details.
    @Mapping(target = "toolId", source = "mcpTool.id")
    @Mapping(target = "name", source = "mcpTool.name")
    @Mapping(target = "serverId", source = "mcpTool.mcpServer.id")
    @Mapping(target = "serverName", source = "mcpTool.mcpServer.name")
    @Mapping(target = "serverUrl", source = "mcpTool.mcpServer.url")
    @Mapping(target = "active", source = "active")
    ResolvedToolDTO toResolvedTool(ChatbotTool assignment);

    /// Combines chatbot identity with its resolved configurations.
    @Mapping(target = "id", source = "chatbot.id")
    @Mapping(target = "name", source = "chatbot.name")
    ChatbotResponseDTO toResponse(Chatbot chatbot, List<BotSpecificationDTO> configurations);
}
