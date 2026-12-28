import pytest
from pydantic import SecretStr

from muchabo.settings import Settings


def test_runtime_settings_load_operator_values_from_env(
    tmp_path,
    monkeypatch: pytest.MonkeyPatch,
) -> None:
    for name in (
        "MUCHABO_MODEL_BASE_URL",
        "MUCHABO_DEFAULT_MODEL",
        "MUCHABO_MODEL_API_KEY",
        "MUCHABO_ADMIN_CONFIG_URL_TEMPLATE",
    ):
        monkeypatch.setenv(name, "environment-override")
        monkeypatch.delenv(name, raising=False)

    secret = "test-only-provider-secret"
    env_file = tmp_path / ".env"
    env_file.write_text(
        "\n".join(
            [
                "MUCHABO_MODEL_BASE_URL=https://model.example/v1",
                "MUCHABO_DEFAULT_MODEL=deployment-model",
                f"MUCHABO_MODEL_API_KEY={secret}",
                "MUCHABO_ADMIN_CONFIG_URL_TEMPLATE=https://admin.example/chatbots/{chatbot_id}/configuration",
            ]
        ),
        encoding="utf-8",
    )

    settings = Settings(_env_file=env_file)

    assert settings.model_base_url == "https://model.example/v1"
    assert settings.default_model == "deployment-model"
    assert settings.model_api_key == SecretStr(secret)
    assert settings.admin_config_url_template == "https://admin.example/chatbots/{chatbot_id}/configuration"
    assert secret not in repr(settings)


def test_runtime_settings_are_optional_when_not_configured(monkeypatch) -> None:
    for name in (
        "MUCHABO_MODEL_BASE_URL",
        "MUCHABO_DEFAULT_MODEL",
        "MUCHABO_MODEL_API_KEY",
        "MUCHABO_ADMIN_CONFIG_URL_TEMPLATE",
    ):
        monkeypatch.delenv(name, raising=False)

    settings = Settings(_env_file=None)

    assert settings.model_base_url is None
    assert settings.default_model is None
    assert settings.model_api_key is None
    assert settings.admin_config_url_template is None
