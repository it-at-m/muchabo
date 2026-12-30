import math
from dataclasses import dataclass
from typing import Literal

from admin_backend_client.models import ChatbotConfigResponseDTO, ModelDTO

DEFAULT_PROMPT = "You are a helpful assistant. Answer clearly and concisely. If you do not know, say so."
DEFAULT_TEMPERATURE = 0.2


@dataclass(frozen=True, slots=True)
class EffectiveAgentConfiguration:
    configuration: ChatbotConfigResponseDTO
    source: Literal["admin", "default"]


def effective_configuration(
    admin_configuration: ChatbotConfigResponseDTO | None,
    default_model: str | None,
) -> EffectiveAgentConfiguration:
    if admin_configuration is not None:
        model_name = admin_configuration.model.model_name if admin_configuration.model is not None else None
        prompt = admin_configuration.prompt
        temperature = admin_configuration.temperature
        normalized_temperature: float | None = None
        if isinstance(temperature, (int, float)) and not isinstance(temperature, bool):
            try:
                normalized_temperature = float(temperature)
            except OverflowError:
                # Treat unrepresentable numeric input as invalid admin config;
                # keep normalized_temperature as None so we fall back to defaults.
                normalized_temperature = None
        if (
            isinstance(model_name, str)
            and bool(model_name.strip())
            and isinstance(prompt, str)
            and normalized_temperature is not None
            and math.isfinite(normalized_temperature)
        ):
            return EffectiveAgentConfiguration(
                configuration=admin_configuration.model_copy(update={"temperature": normalized_temperature}),
                source="admin",
            )

    configured_default = default_model if isinstance(default_model, str) else None
    if configured_default is not None and not configured_default.strip():
        configured_default = None
    return EffectiveAgentConfiguration(
        configuration=ChatbotConfigResponseDTO(
            model=ModelDTO(model_name=configured_default) if configured_default is not None else None,
            prompt=DEFAULT_PROMPT,
            temperature=DEFAULT_TEMPERATURE,
        ),
        source="default",
    )
