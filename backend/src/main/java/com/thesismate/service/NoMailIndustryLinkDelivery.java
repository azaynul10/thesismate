package com.thesismate.service;

import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** F22, every profile except dev: no mail service is configured, so nothing is sent and the link is not logged. */
@Component
@Profile("!dev")
public class NoMailIndustryLinkDelivery implements IndustryLinkDelivery {

    private static final Logger log = LoggerFactory.getLogger(NoMailIndustryLinkDelivery.class);

    @Override
    public void deliver(String toEmail, String toName, String studentName, String url, LocalDateTime expiresAt) {
        log.warn("F22: no mail service is configured, so the verification link for {} was not delivered", toEmail);
    }
}
