"""Validate the admin-owned bot specification at the runtime boundary."""

import re
from collections.abc import Mapping
from typing import Any
from urllib.parse import urlsplit

from muchabo_contract.models.bot_specification_dto import BotSpecificationDTO


def validate_bot_spec(value: Mapping[str, Any]) -> BotSpecificationDTO:
    """Apply generated field constraints and the admin contract's semantic rules."""
    specification = BotSpecificationDTO.model_validate(value)
    if specification.created_at.utcoffset() is None:
        raise ValueError("createdAt must include an offset")

    tool_ids = set()
    for tool in specification.tools:
        if tool.tool_id in tool_ids:
            raise ValueError("a tool may be assigned only once")
        tool_ids.add(tool.tool_id)
        if not _safe_server_address(tool.server_url):
            raise ValueError("server address must not include user-info, query, or fragment")
    return specification


def _safe_server_address(address: str) -> bool:
    """Match the admin contract's credential-safe URI policy without echoing values."""
    if any(ord(character) <= 32 or character in '<>"{}|\\^`' for character in address):
        return False
    if "?" in address or "#" in address or re.search(r"%(?![0-9a-fA-F]{2})", address):
        return False
    try:
        return urlsplit(address).username is None
    except ValueError:
        return False
