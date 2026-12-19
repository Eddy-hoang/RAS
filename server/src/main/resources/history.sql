CREATE TABLE IF NOT EXISTS ras_history (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at timestamptz NOT NULL,
    client_id text NOT NULL,
    category text NOT NULL CHECK (category IN ('Connection','Application','Console')),
    action text NOT NULL,
    result text NOT NULL,
    duration_ms bigint NOT NULL CHECK (duration_ms >= 0)
);
CREATE INDEX IF NOT EXISTS ras_history_time ON ras_history (occurred_at);
