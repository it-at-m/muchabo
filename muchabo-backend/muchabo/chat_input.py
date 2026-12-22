import json
from dataclasses import dataclass
from uuid import UUID

from ag_ui.core import RunAgentInput
from pydantic import ValidationError
from pydantic_ai.ui.ag_ui import AGUIAdapter


class ChatInputError(ValueError):
    """An actionable error in the supported subset of AG-UI input."""


@dataclass(frozen=True, slots=True)
class ChatInput:
    chatbot_id: UUID
    run_input: RunAgentInput


def parse_chat_input(chatbot_id: str, body: bytes) -> ChatInput:
    try:
        parsed_chatbot_id = UUID(chatbot_id)
    except (ValueError, TypeError, AttributeError) as error:
        raise ChatInputError("chatbot_id must be a valid UUID.") from error

    try:
        payload = json.loads(body)
    except (json.JSONDecodeError, UnicodeDecodeError) as error:
        raise ChatInputError("Request body must contain valid JSON.") from error

    if not isinstance(payload, dict):
        raise ChatInputError("Request body must be a JSON object.")

    protocol_version = payload.get("protocolVersion")
    if protocol_version is not None and not isinstance(protocol_version, str):
        raise ChatInputError("protocolVersion must be a string when provided.")

    for field, expected_type, expected_empty in (
        ("state", dict, {}),
        ("tools", list, []),
        ("context", list, []),
        ("forwardedProps", dict, {}),
    ):
        value = payload.get(field, expected_empty)
        if not isinstance(value, expected_type) or value != expected_empty:
            raise ChatInputError(f"{field} is not supported; send its empty default value.")

    messages = payload.get("messages")
    if not isinstance(messages, list) or not messages:
        raise ChatInputError("messages must contain at least one user message.")

    for index, message in enumerate(messages):
        if not isinstance(message, dict):
            raise ChatInputError(f"messages[{index}] must be an object.")
        if not isinstance(message.get("id"), str) or not message["id"].strip():
            raise ChatInputError(f"messages[{index}].id must be a non-empty string.")
        role = message.get("role")
        if role not in ("user", "assistant"):
            raise ChatInputError(f"messages[{index}].role must be 'user' or 'assistant'.")
        if not isinstance(message.get("content"), str):
            raise ChatInputError(f"messages[{index}].content must be plain text; multimodal content is unsupported.")
        if message.get("toolCalls") or message.get("tool_calls"):
            raise ChatInputError("Tool calls are not supported in chat history.")

    if messages[-1]["role"] != "user":
        raise ChatInputError("The final message must have the user role.")
    if not messages[-1]["content"].strip():
        raise ChatInputError("The current user message must not be empty or whitespace.")

    try:
        run_input = AGUIAdapter.build_run_input(body)
    except (ValidationError, ValueError, TypeError) as error:
        raise ChatInputError("Request body is not a valid AG-UI run input; check the message and protocol fields.") from error

    return ChatInput(chatbot_id=parsed_chatbot_id, run_input=run_input)
