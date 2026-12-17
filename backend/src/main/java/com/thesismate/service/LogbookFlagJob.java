package com.thesismate.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * F22: every morning, flags the logbook weeks that are still unverified a week after they ended.
 * The time can be changed with thesismate.reminders.logbook-flag-cron.
 */
@Component
public class LogbookFlagJob {

    private static final Logger log = LoggerFactory.getLogger(LogbookFlagJob.class);

    private final LogbookService service;

    public LogbookFlagJob(LogbookService service) {
        this.service = service;
    }

    @Scheduled(cron = "${thesismate.reminders.logbook-flag-cron:0 0 9 * * *}")
    public void run() {
        try {
            int flagged = service.notifyFlaggedWeeks();
            if (flagged > 0) {
                log.info("Unverified logbook weeks flagged for {} placement(s)", flagged);
            }
        } catch (RuntimeException e) {
            log.warn("Logbook flag job failed", e);
        }
    }
}
