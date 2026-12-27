package pl.wishka.earlyaccess.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import pl.wishka.user.api.AccountDeleting;

/** D-42: unconfirmed addresses go when their link expires; the rest after the launch date. */
@Component
public class EarlyAccessRetentionJobs {

    private static final Logger log = LoggerFactory.getLogger(EarlyAccessRetentionJobs.class);

    private final EarlyAccessService service;

    public EarlyAccessRetentionJobs(EarlyAccessService service) {
        this.service = service;
    }

    /** D-47: deleting an account also takes its address off the list. */
    @EventListener
    public void onAccountDeleting(AccountDeleting event) {
        service.forget(event.addresses());
    }

    @Scheduled(cron = "0 5 * * * *")
    public void deleteExpiredPending() {
        int deleted = service.deleteExpiredPending();
        if (deleted > 0) {
            log.info("Deleted {} unconfirmed early-access addresses with expired links", deleted);
        }
    }

    @Scheduled(cron = "0 15 0 * * *", zone = "${app.early-access.zone}")
    public void purgeAfterLaunch() {
        int deleted = service.purgeAfterLaunch();
        if (deleted > 0) {
            log.info("Deleted {} early-access addresses after the launch date", deleted);
        }
    }
}
