package pl.wishka.reservation.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Every 5 minutes: releases overdue reservations and sends reminders (D-37). */
@Component
class DueDateJob {

    private static final Logger log = LoggerFactory.getLogger(DueDateJob.class);

    private final DueDateService service;

    DueDateJob(DueDateService service) {
        this.service = service;
    }

    @Scheduled(cron = "0 */5 * * * *")
    void run() {
        int expired = 0;
        for (int batch = service.expireOverdue(); batch > 0; batch = service.expireOverdue()) {
            expired += batch;
        }
        int reminded = 0;
        for (int batch = service.remindDueSoon(); batch > 0; batch = service.remindDueSoon()) {
            reminded += batch;
        }
        if (expired + reminded > 0) {
            log.info("Released {} overdue reservations, sent {} reminders", expired, reminded);
        }
    }
}
