package de.muenchen.oss.muchabo.chatbot;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import de.muenchen.oss.muchabo.chatbot.dto.BotSpecificationDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotConfigurationDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotCreateRequestDTO;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotMapper;
import de.muenchen.oss.muchabo.chatbot.dto.ChatbotToolRequestDTO;
import de.muenchen.oss.muchabo.model.Model;
import de.muenchen.oss.muchabo.model.ModelRepository;
import de.muenchen.oss.muchabo.mcp.McpToolRepository;
import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mapstruct.factory.Mappers;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class ChatbotServiceTest {

    @Mock private ChatbotRepository chatbots;
    @Mock private ChatbotConfigRepository configurations;
    @Mock private ModelRepository models;
    @Mock private McpToolRepository tools;
    @Mock private Validator validator;
    @Mock private EntityManager entityManager;
    private ChatbotService service;

    @BeforeEach
    void setUp() {
        service = new ChatbotService(chatbots, configurations, models, tools, Mappers.getMapper(ChatbotMapper.class), validator, entityManager);
    }

    @Test
    void givenMissingModel_thenNothingIsSaved() {
        final ChatbotCreateRequestDTO request = request();
        when(models.findById(request.configuration().getModelId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(chatbots, configurations, entityManager);
    }

    @Test
    void givenMissingTool_thenNothingIsSaved() {
        final ChatbotCreateRequestDTO request = request();
        final ChatbotToolRequestDTO tool = new ChatbotToolRequestDTO();
        tool.setToolId(UUID.randomUUID());
        request.configuration().setTools(List.of(tool));
        when(models.findById(request.configuration().getModelId())).thenReturn(Optional.of(new Model()));
        when(tools.findById(tool.getToolId())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.create(request)).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(chatbots, configurations, entityManager);
    }

    @Test
    void givenValidConfiguration_thenResultContainsCreatedValues() {
        final ChatbotCreateRequestDTO request = request();
        final Model model = new Model();
        model.setId(request.configuration().getModelId());
        model.setModelName("example-model");
        when(models.findById(model.getId())).thenReturn(Optional.of(model));
        when(chatbots.saveAndFlush(any(Chatbot.class))).thenAnswer(invocation -> {
            final Chatbot chatbot = invocation.getArgument(0);
            chatbot.setId(UUID.randomUUID());
            return chatbot;
        });
        when(configurations.saveAndFlush(any(ChatbotConfig.class))).thenAnswer(invocation -> {
            final ChatbotConfig config = invocation.getArgument(0);
            config.setId(UUID.randomUUID());
            config.setCreatedAt(OffsetDateTime.parse("2026-12-01T00:00:00Z"));
            return config;
        });
        when(validator.validate(any(BotSpecificationDTO.class))).thenReturn(Set.of());

        final var response = service.create(request);

        assertThat(response.id()).isNotNull();
        assertThat(response.name()).isEqualTo("Example");
        assertThat(response.configurations()).singleElement().satisfies(config -> {
            assertThat(config.getId()).isNotNull();
            assertThat(config.getModelId()).isEqualTo(model.getId());
            assertThat(config.getPrompt()).isEqualTo("Example prompt");
            assertThat(config.getTemperature()).isEqualTo(0.7);
            assertThat(config.getVersion()).isEqualTo("v1");
            assertThat(config.getCreatedAt()).isNotNull();
            assertThat(config.getTools()).isEmpty();
        });
    }

    private static ChatbotCreateRequestDTO request() {
        final var configuration = new ChatbotConfigurationDTO();
        configuration.setModelId(UUID.fromString("00000000-0000-4000-8000-000000000001"));
        configuration.setPrompt("Example prompt");
        configuration.setTemperature(0.7);
        configuration.setVersion("v1");
        return new ChatbotCreateRequestDTO("Example", configuration);
    }
}
