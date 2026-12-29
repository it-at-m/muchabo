import json
from dataclasses import dataclass
from uuid import UUID

from ag_ui.core import RunAgentInput
from pydantic import ValidationError
from pydantic_ai.ui.ag_ui import AGUIAdapter

# Valid AG-UI run input nests only a few levels; the fixed limit keeps parser
# recursion bounded deterministically on every platform and Python build.
_MAX_JSON_DEPTH = 64


class ChatInputError(ValueError):
    """An actionable error in the supported subset of AG-UI input."""


@dataclass(frozen=True, slots=True)
class ChatInput:
    chatbot_id: UUID
    run_input: RunAgentInput


def _reject_excessive_json_depth(body: bytes) -> None:
    """Raise ValueError when JSON container nesting exceeds _MAX_JSON_DEPTH.

    Scanning the raw brackets up front, skipping string contents, enforces the
    limit deterministically; without it, deep nesting would only fail when the
    interpreter's stack-dependent recursion limit happens to be exceeded.
    """
    depth = 0
    in_string = False
    escaped = False
    for byte in body:
        if in_string:
            if escaped:
                escaped = False
            elif byte == 0x5C:  # backslash begins an escape within a string
                escaped = True
            elif byte == 0x22:  # quote ends the string
                in_string = False
        elif byte == 0x22:
            in_string = True
        elif byte in (0x5B, 0x7B):  # '[' or '{'
            depth += 1
            if depth > _MAX_JSON_DEPTH:
                raise ValueError("JSON nesting exceeds the supported depth.")
        elif byte in (0x5D, 0x7D):  # ']' or '}'
            depth -= 1


def parse_chat_input(chatbot_id: str, body: bytes) -> ChatInput:
    try:
        parsed_chatbot_id = UUID(chatbot_id)
    except (ValueError, TypeError, AttributeError) as error:
        raise ChatInputError("chatbot_id must be a valid UUID.") from error

    try:
        _reject_excessive_json_depth(body)
        payload = json.loads(body)
    except (ValueError, RecursionError) as error:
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
