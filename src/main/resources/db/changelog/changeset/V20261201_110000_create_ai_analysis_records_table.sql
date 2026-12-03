-- liquibase formatted sql

-- changeset anastasia:V20261201_110000_create_ai_analysis_records_table
CREATE TABLE IF NOT EXISTS ai_analysis_records (
    id UUID PRIMARY KEY,
    application_id UUID,
    vacancy_id UUID,
    file_name VARCHAR(255),
    content_type VARCHAR(128),
    status VARCHAR(32) NOT NULL,
    matching_score INTEGER,
    passed BOOLEAN,
    summary TEXT,
    category VARCHAR(128),
    recommendation TEXT,
    strengths TEXT,
    weaknesses TEXT,
    suggested_questions TEXT,
    extracted_highlights TEXT,
    error_message TEXT,
    processing_time_ms BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ai_analysis_records_application_id
    ON ai_analysis_records(application_id);
CREATE INDEX IF NOT EXISTS idx_ai_analysis_records_status
    ON ai_analysis_records(status);
CREATE INDEX IF NOT EXISTS idx_ai_analysis_records_content_type
    ON ai_analysis_records(content_type);
CREATE INDEX IF NOT EXISTS idx_ai_analysis_records_created_at
    ON ai_analysis_records(created_at DESC);
