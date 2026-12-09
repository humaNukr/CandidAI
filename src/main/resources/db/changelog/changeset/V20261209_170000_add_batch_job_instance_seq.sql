-- liquibase formatted sql

-- changeset denys:V20261209_170000_add_batch_job_instance_seq
-- Spring Batch 6 renamed the job instance sequence BATCH_JOB_SEQ -> BATCH_JOB_INSTANCE_SEQ
-- (see schema-postgresql.sql in spring-batch-core 6.x). The JDBC JobRepository needs it to persist job instances.
-- BATCH_* tables were never written before this change (in-memory job repository), so no ids can collide.
CREATE SEQUENCE IF NOT EXISTS BATCH_JOB_INSTANCE_SEQ MAXVALUE 9223372036854775807 NO CYCLE;
