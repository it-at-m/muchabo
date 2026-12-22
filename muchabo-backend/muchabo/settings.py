from pydantic import SecretStr
from pydantic_settings import BaseSettings, SettingsConfigDict


class Settings(BaseSettings):
    model_config = SettingsConfigDict(env_prefix="MUCHABO_", env_file=".env", extra="ignore")

    app_name: str = "muchabo backend"
    log_level: str = "INFO"
    model_base_url: str | None = None
    default_model: str | None = None
    model_api_key: SecretStr | None = None
    admin_config_url_template: str | None = None


settings = Settings()
