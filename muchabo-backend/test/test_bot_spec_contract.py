"""Exercise the admin-owned contract against runtime validation."""

import json
from pathlib import Path
from typing import Any

import pytest

from muchabo.bot_spec_contract import validate_bot_spec

FIXTURE_PATH = Path(__file__).resolve().parents[2] / "specs/002-create-configured-chatbot/contracts/fixtures/bot-spec-cases.json"
FIXTURES: dict[str, Any] = json.loads(FIXTURE_PATH.read_text(encoding="utf-8"))
CASES: list[dict[str, Any]] = FIXTURES["cases"]


def resolved_spec(case: dict[str, Any]) -> dict[str, Any]:
    """Resolve fixture references as the admin service does before validation."""
    config = case["request"]["configuration"]
    references = FIXTURES["references"]
    tools_by_id = {tool["id"]: tool for tool in references["tools"]}
    result: dict[str, Any] = {
        "id": "00000000-0000-4000-8000-000000000005",
        "modelId": config["modelId"],
        "modelName": references["model"]["name"],
        "createdAt": "2026-12-01T00:00:00Z",
    }
    for field in ("prompt", "temperature", "version"):
        if field in config:
            result[field] = config[field]
    result["tools"] = [
        {
            "toolId": assignment["toolId"],
            "name": tools_by_id[assignment["toolId"]]["name"],
            "serverId": references["server"]["id"],
            "serverName": references["server"]["name"],
            "serverUrl": references["server"]["url"],
            "active": assignment.get("active", True),
        }
        for assignment in config.get("tools", [])
    ]
    overrides = case.get("resolvedOverrides", {})
    if "createdAt" in overrides:
        result["createdAt"] = overrides["createdAt"]
    if "toolServerUrl" in overrides:
        result["tools"][0]["serverUrl"] = overrides["toolServerUrl"]
    return result


@pytest.mark.parametrize("case", CASES, ids=[case["id"] for case in CASES])
def test_admin_contract_is_enforced(case: dict[str, Any]) -> None:
    """The runtime applies the applicable admin-defined rules to resolved specs."""
    if case["runtimeExpected"] == "not-applicable":
        pytest.skip("Reference existence and chatbot name are administrative rules.")
    if case["runtimeExpected"] == "accept":
        assert validate_bot_spec(resolved_spec(case)) is not None
    else:
        with pytest.raises(ValueError):
            validate_bot_spec(resolved_spec(case))
