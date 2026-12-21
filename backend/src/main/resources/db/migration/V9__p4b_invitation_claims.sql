-- Phase 4b (D-45): an account with an unconfirmed email that accepts an invitation claims it. Nobody else can use the
-- link afterwards; membership starts automatically once that account confirms its email. Resend and re-invite clear
-- the claim. Deleting the claiming account frees the invitation again.
ALTER TABLE invitations
    ADD COLUMN claimed_by_user_id BIGINT,
    ADD COLUMN claimed_at         TIMESTAMPTZ,
    ADD CONSTRAINT fk_invitations_claimed_by FOREIGN KEY (claimed_by_user_id) REFERENCES users (id) ON DELETE SET NULL,
    ADD CONSTRAINT ck_invitations_claim CHECK (claimed_by_user_id IS NULL OR claimed_at IS NOT NULL);

CREATE INDEX ix_invitations_claimed_by ON invitations (claimed_by_user_id) WHERE status = 'PENDING';
