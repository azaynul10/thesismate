package com.thesismate.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HexFormat;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.LinkIssuedView;
import com.thesismate.model.AppUser;
import com.thesismate.model.IndustryLink;
import com.thesismate.model.PlacementApplication;
import com.thesismate.model.Role;
import com.thesismate.repository.IndustryLinkRepository;

/**
 * F22: creates and checks the secure link the industry supervisor uses without an account. The token is
 * 256 random bits, only its SHA-256 hash is stored, a link is valid for VALID_DAYS days and a newer link
 * for the same placement revokes the older ones. The link goes to the industry supervisor's email through
 * IndustryLinkDelivery. It is never returned to the intern. The internal supervisor and the coordinator get
 * it back on screen ("Show link") so they can pass it on while no mail server exists.
 */
@Service
public class IndustryLinkService {

    public static final int VALID_DAYS = 7;
    public static final int MIN_MINUTES_BETWEEN_LINKS = 5;
    static final String INVALID = "This link is not valid or has expired";

    private static final SecureRandom RANDOM = new SecureRandom();

    private final IndustryLinkRepository links;
    private final InternshipAccess access;
    private final IndustryLinkDelivery delivery;
    private final Clock clock;
    private final String publicBaseUrl;

    public IndustryLinkService(IndustryLinkRepository links, InternshipAccess access,
                               IndustryLinkDelivery delivery, Clock clock,
                               @Value("${thesismate.public-base-url:http://localhost:5173}") String publicBaseUrl) {
        this.links = links;
        this.access = access;
        this.delivery = delivery;
        this.clock = clock;
        this.publicBaseUrl = publicBaseUrl.endsWith("/")
                ? publicBaseUrl.substring(0, publicBaseUrl.length() - 1) : publicBaseUrl;
    }

    /** The intern sends a link for their own placement. */
    @Transactional
    public LinkIssuedView issueForIntern(Long studentId) {
        PlacementApplication placement = access.internsPlacement(studentId);
        return issue(access.requireUser(studentId), placement, false);
    }

    /** The internal supervisor or the coordinator sends a link for a placement. */
    @Transactional
    public LinkIssuedView issueForStaff(Long userId, Long placementId) {
        AppUser user = access.requireUser(userId);
        PlacementApplication placement = access.approved(placementId);
        if (!access.isInternalSupervisor(user, placement) && user.getRole() != Role.COORDINATOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN,
                    "Only the internal supervisor or the coordinator can send this link");
        }
        return issue(user, placement, true);
    }

    private LinkIssuedView issue(AppUser sender, PlacementApplication placement, boolean revealLink) {
        LocalDateTime now = LocalDateTime.now(clock);
        // the wait only limits the intern; staff can always create a fresh link
        if (!revealLink) links.findFirstByPlacementIdOrderByCreatedAtDesc(placement.getId()).ifPresent(last -> {
            if (last.getCreatedAt().isAfter(now.minusMinutes(MIN_MINUTES_BETWEEN_LINKS))) {
                throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                        "A link was sent a moment ago. Wait " + MIN_MINUTES_BETWEEN_LINKS
                                + " minutes before sending another");
            }
        });
        for (IndustryLink old : links.findByPlacementIdAndRevokedAtIsNull(placement.getId())) {
            old.revoke(now);
        }
        byte[] raw = new byte[32];
        RANDOM.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        LocalDateTime expiresAt = now.plusDays(VALID_DAYS);
        links.save(new IndustryLink(placement, sha256Hex(token), sender, now, expiresAt));

        String url = publicBaseUrl + "/industry/" + token;
        delivery.deliver(placement.getIndustrySupervisorEmail(), placement.getIndustrySupervisorName(),
                placement.getStudent().getFullName(), url, expiresAt);
        return new LinkIssuedView(InternshipAccess.maskEmail(placement.getIndustrySupervisorEmail()), expiresAt,
                revealLink ? url : null);
    }

    /** The link behind a token, or 404 for an unknown, revoked or expired one (the same answer for all three). */
    @Transactional
    public IndustryLink resolve(String token) {
        if (token == null || token.length() < 20 || token.length() > 100) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, INVALID);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        IndustryLink link = links.findByTokenHash(sha256Hex(token))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, INVALID));
        if (!link.usableAt(now) || link.getPlacement().getStatus() != PlacementApplication.Status.APPROVED) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, INVALID);
        }
        link.markUsed(now);
        return link;
    }

    public static String sha256Hex(String text) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }
}
