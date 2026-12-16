ALTER TABLE chatbot_config ADD COLUMN is_active BOOLEAN NOT NULL DEFAULT FALSE;

CREATE UNIQUE INDEX uq_chatbot_config_active ON chatbot_config (chatbot_id) WHERE is_active;
