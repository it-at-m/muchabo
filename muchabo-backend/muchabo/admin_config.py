import asyncio
from uuid import UUID

import httpx

from .settings import Settings


async def lookup_configuration(client: httpx.AsyncClient, chatbot_id: UUID, runtime_settings: Settings) -> object | None:
    template = runtime_settings.admin_config_url_template
    if not template or "{chatbot_id}" not in template:
        return None

    try:
        url = template.format(chatbot_id=chatbot_id)
    except KeyError, IndexError, ValueError, AttributeError:
        return None

    try:
        async with asyncio.timeout(2.0):
            response = await client.get(
                url,
                timeout=httpx.Timeout(1.5, connect=0.5),
            )
    except httpx.HTTPError, httpx.InvalidURL, TimeoutError, ValueError:
        return None

    if not 200 <= response.status_code < 300:
        return None

    try:
        return response.json()
    except ValueError, UnicodeDecodeError:
        return None
