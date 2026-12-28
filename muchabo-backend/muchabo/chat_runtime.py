import asyncio
from collections.abc import AsyncGenerator
from contextlib import aclosing
from typing import cast

from ag_ui.core import BaseEvent, CustomEvent, RunErrorEvent
from pydantic_ai import Agent
from pydantic_ai.models.openai import OpenAIChatModel
from pydantic_ai.profiles.openai import OpenAIModelProfile
from pydantic_ai.providers.openai import OpenAIProvider
from pydantic_ai.run import AgentRunResult
from pydantic_ai.ui import SSE_CONTENT_TYPE
from pydantic_ai.ui.ag_ui import AGUIAdapter
from starlette.responses import Response

from .agent_config import EffectiveAgentConfiguration
from .chat_input import ChatInput
from .settings import Settings

FALLBACK_MESSAGE = "The default agent configuration is being used."
GENERIC_RUN_ERROR = "The response could not be generated. Please try again."


# TODO: consider moving provider init and chat model init into ModelRegistry and build on startup to catch errors early
def build_agent(configuration: EffectiveAgentConfiguration, runtime_settings: Settings) -> Agent[None, str]:
    model = configuration.configuration.model
    model_name = model.model_name if model is not None else None
    if not model_name or not runtime_settings.model_base_url:
        return Agent()

    api_key = runtime_settings.model_api_key.get_secret_value() if runtime_settings.model_api_key is not None else "not-needed"
    provider = OpenAIProvider(
        base_url=runtime_settings.model_base_url,
        api_key=api_key,
    )
    profile: OpenAIModelProfile = {"openai_chat_streaming_requires_finish_reason": True}
    model = OpenAIChatModel(
        model_name,
        provider=provider,
        profile=profile,
    )
    return Agent(model)


def streaming_response(
    chat_input: ChatInput,
    configuration: EffectiveAgentConfiguration,
    agent: Agent[None, str],
) -> Response:
    effective_configuration = configuration.configuration
    prompt = effective_configuration.prompt
    temperature = effective_configuration.temperature
    assert prompt is not None
    assert temperature is not None
    adapter = AGUIAdapter(
        agent=agent,
        run_input=chat_input.run_input,
        accept=SSE_CONTENT_TYPE,
        manage_system_prompt="server",  # The server supplies its prompt through run_stream instructions.
        manage_message_history="client",  # The request's messages provide history and the current user turn.
    )

    async def on_complete(result: AgentRunResult[str]):
        finish_reason = result.response.finish_reason
        if finish_reason == "length":
            yield RunErrorEvent(message=GENERIC_RUN_ERROR)

    async def sanitized_events():
        fallback_sent = False
        try:
            async with agent:
                events = adapter.run_stream(
                    instructions=prompt,
                    model_settings={"temperature": float(temperature)},
                    toolsets=[],
                    on_complete=on_complete,
                )
                async with aclosing(cast(AsyncGenerator[BaseEvent, None], events)):
                    async for event in events:
                        if event.type == "RUN_STARTED":
                            yield event
                            if configuration.source == "default" and not fallback_sent:
                                yield CustomEvent(
                                    name="configuration_fallback",
                                    value={"message": FALLBACK_MESSAGE},
                                )
                                fallback_sent = True
                            continue

                        if configuration.source == "default" and not fallback_sent:
                            yield CustomEvent(
                                name="configuration_fallback",
                                value={"message": FALLBACK_MESSAGE},
                            )
                            fallback_sent = True

                        if event.type == "RUN_ERROR":
                            event = event.model_copy(update={"message": GENERIC_RUN_ERROR})
                        yield event
        except asyncio.CancelledError:
            raise
        except Exception:
            if configuration.source == "default" and not fallback_sent:
                yield CustomEvent(
                    name="configuration_fallback",
                    value={"message": FALLBACK_MESSAGE},
                )
            yield RunErrorEvent(message=GENERIC_RUN_ERROR)

    return adapter.streaming_response(sanitized_events())
