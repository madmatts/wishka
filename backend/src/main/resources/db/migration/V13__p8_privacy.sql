-- Phase 8: who a notification names (D-47). When such a person deletes their account, everything naming them is deleted
-- too, also from other people's notification centers. The name itself is only text and two people can share it.

ALTER TABLE outbox_events ADD COLUMN mentions BIGINT[] NOT NULL DEFAULT '{}';
ALTER TABLE notifications ADD COLUMN mentions BIGINT[] NOT NULL DEFAULT '{}';

-- Waiting events: found by item, list, invitation or address.
UPDATE outbox_events o
SET mentions = ARRAY(
    SELECT i.owner_id FROM items i WHERE i.id::text = o.payload ->> 'itemId'
    UNION
    SELECT w.owner_id FROM wishlists w WHERE w.id::text = substring(o.payload ->> 'actionUrl' FROM '/shared/lists/(\d+)$')
    UNION
    SELECT c.owner_id FROM invitations v JOIN circles c ON c.id = v.circle_id
    WHERE v.id::text = substring(o.payload ->> 'appPath' FROM '^/invitations/(\d+)$')
    UNION
    SELECT u.id FROM users u WHERE u.email::text IN (o.payload ->> 'askerEmail', o.payload ->> 'memberEmail')
)
WHERE o.status = 'PENDING';

-- Older entries hold only a name, which can't be matched to an account safely. Emails already carried the same content.
DELETE FROM notifications WHERE params ?| ARRAY['inviterName', 'memberName', 'ownerName', 'askerName'];
DELETE FROM outbox_events
WHERE status <> 'PENDING' AND payload ?| ARRAY['inviterName', 'memberName', 'ownerName', 'askerName'];
