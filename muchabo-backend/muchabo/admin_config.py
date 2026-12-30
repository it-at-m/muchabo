import asyncio
from uuid import UUID

import httpx
from admin_backend_client.api import ChatbotConfigControllerApi
from admin_backend_client.exceptions import ApiException
from admin_backend_client.models import ChatbotConfigResponseDTO


async def lookup_configuration(
    client: ChatbotConfigControllerApi | None,
    chatbot_id: UUID,
) -> ChatbotConfigResponseDTO | None:
    if client is None:
        return None

    try:
        async with asyncio.timeout(2.0):
            return await client.get_active(
                chatbot_id,
                _request_timeout=(0.5, 1.5),
            )
    except ApiException, httpx.HTTPError, httpx.InvalidURL, LookupError, TimeoutError, TypeError, ValueError:
        return None
