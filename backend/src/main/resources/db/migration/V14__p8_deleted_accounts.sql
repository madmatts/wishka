-- Accounts deleted lately, so that they are deleted again if an older backup is restored (privacy policy).
-- Only the bare id. It could be given to someone else after a restore, so created_at tells the two apart.
-- Rows are dropped once no backup can still contain the account (docs/backup-runbook.md).
CREATE TABLE deleted_accounts (
    user_id    BIGINT      NOT NULL PRIMARY KEY,
    created_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ NOT NULL
);
