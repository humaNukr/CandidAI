-- liquibase formatted sql

-- changeset artem:V20261210_120000_add_user_notification_email
ALTER TABLE users
    ADD COLUMN IF NOT EXISTS notification_email VARCHAR(150);
