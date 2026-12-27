package pl.wishka.sharing.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Every minute: announces lists whose owner has stopped adding items (D-22). One failing list doesn't stop the rest. */
@Component
class ListAdditionsJob {

    private static final Logger log = LoggerFactory.getLogger(ListAdditionsJob.class);

    private final ListAdditionsService service;

    ListAdditionsJob(ListAdditionsService service) {
        this.service = service;
    }

    @Scheduled(cron = "30 * * * * *")
    void run() {
        for (Long wishlistId : service.settled()) {
            try {
                service.announce(wishlistId);
            } catch (RuntimeException e) {
                log.error("Could not announce new items on list {}", wishlistId, e);
            }
        }
    }
}
