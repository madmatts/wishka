package pl.wishka.circle.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Hourly: pending invitations past their 7 days become expired; stale ones are deleted after 30 days. */
@Component
public class InvitationExpiryJob {

    private static final Logger log = LoggerFactory.getLogger(InvitationExpiryJob.class);

    private final CircleInvitationService invitations;

    public InvitationExpiryJob(CircleInvitationService invitations) {
        this.invitations = invitations;
    }

    @Scheduled(cron = "0 20 * * * *")
    public void run() {
        int expired = invitations.expireAndPurge();
        if (expired > 0) {
            log.info("Marked {} circle invitations as expired", expired);
        }
    }
}
