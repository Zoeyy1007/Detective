ALTER TABLE messages
    ADD COLUMN cached_input_tokens INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN cache_write_tokens INTEGER NOT NULL DEFAULT 0;

ALTER TABLE messages
    ADD CONSTRAINT messages_cached_input_tokens_nonnegative CHECK (cached_input_tokens >= 0),
    ADD CONSTRAINT messages_cache_write_tokens_nonnegative CHECK (cache_write_tokens >= 0);
