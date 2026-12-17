package com.thesismate.service;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** F22, dev profile only: prints the link in the backend console so it can be tried without email. */
@Component
@Profile("dev")
public class DevLoggingIndustryLinkDelivery implements IndustryLinkDelivery {

    private static final Logger log = LoggerFactory.getLogger(DevLoggingIndustryLinkDelivery.class);

    @Override
    public void deliver(String toEmail, String toName, String studentName, String url, LocalDateTime expiresAt) {
        log.info("F22 dev: verification link for {} <{}> about intern {} (valid until {}): {}",
                toName, toEmail, studentName, expiresAt, url);
    }
}
