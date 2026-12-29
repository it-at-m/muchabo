import math
from dataclasses import dataclass
from typing import Literal

DEFAULT_PROMPT = "You are a helpful assistant. Answer clearly and concisely. If you do not know, say so."
DEFAULT_TEMPERATURE = 0.2


@dataclass(frozen=True, slots=True)
class EffectiveAgentConfiguration:
    model_name: str | None
    prompt: str
    temperature: float
    source: Literal["admin", "default"]


def effective_configuration(admin_configuration: object, default_model: str | None) -> EffectiveAgentConfiguration:
    if isinstance(admin_configuration, dict):
        model = admin_configuration.get("model")
        model_name = model.get("modelName") if isinstance(model, dict) else None
        prompt = admin_configuration.get("prompt")
        temperature = admin_configuration.get("temperature")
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
                model_name=model_name,
                prompt=prompt,
                temperature=normalized_temperature,
                source="admin",
            )

    configured_default = default_model if isinstance(default_model, str) else None
    if configured_default is not None and not configured_default.strip():
        configured_default = None
    return EffectiveAgentConfiguration(
        model_name=configured_default,
        prompt=DEFAULT_PROMPT,
        temperature=DEFAULT_TEMPERATURE,
        source="default",
    )
