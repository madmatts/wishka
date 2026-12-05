package pl.wishka.scraping.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * At most one request per shop every {@code hostInterval}, shared by all users (R5). Komputronik answered 429 to a
 * second request within seconds; being polite keeps the IP off such lists.
 *
 * <p>Each caller reserves the next free slot and sleeps until it (cheap on virtual threads). If the queue is longer
 * than {@code maxThrottleWait}, the caller gets {@code false} and shows "fill in manually" instead of waiting.
 */
@Component
class HostThrottle {

    private final Map<String, Instant> nextFreeSlot = new ConcurrentHashMap<>();
    private final ScrapingProperties properties;
    private final Clock clock;

    HostThrottle(ScrapingProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    boolean acquire(String host) {
        Duration interval = properties.hostInterval();
        if (interval.isZero()) {
            return true;
        }
        Instant now = clock.instant();
        Instant[] reserved = new Instant[1];
        nextFreeSlot.compute(host, (h, next) -> {
            Instant slot = next == null || next.isBefore(now) ? now : next;
            if (Duration.between(now, slot).compareTo(properties.maxThrottleWait()) > 0) {
                reserved[0] = null;
                return next;
            }
            reserved[0] = slot;
            return slot.plus(interval);
        });
        if (reserved[0] == null) {
            return false;
        }
        long waitMillis = Duration.between(now, reserved[0]).toMillis();
        if (waitMillis > 0) {
            try {
                Thread.sleep(waitMillis);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return true;
    }

    @Scheduled(fixedDelayString = "PT10M", initialDelayString = "PT10M")
    void forgetIdleHosts() {
        Instant now = clock.instant();
        nextFreeSlot.values().removeIf(next -> next.isBefore(now));
    }
}
