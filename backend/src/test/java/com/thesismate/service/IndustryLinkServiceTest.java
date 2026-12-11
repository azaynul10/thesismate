package com.thesismate.service;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.function.Executable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.InternshipDtos.LinkIssuedView;
import com.thesismate.model.IndustryLink;
import com.thesismate.model.PlacementApplication;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.IndustryLinkRepository;
import com.thesismate.repository.InternshipPlacementRepository;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class IndustryLinkServiceTest {

    @Mock IndustryLinkRepository links;
    @Mock IndustryLinkDelivery delivery;
    @Mock InternshipPlacementRepository placements;
    @Mock AppUserRepository users;

    private InternshipTestData data;
    private PlacementApplication placement;
    private IndustryLinkService service;
    private LocalDateTime now;

    @BeforeEach
    void setUp() {
        data = new InternshipTestData();
        placement = data.placement;
        ZoneId zone = ZoneId.systemDefault();
        Clock clock = Clock.fixed(LocalDate.of(2026, 12, 11).atTime(10, 0).atZone(zone).toInstant(), zone);
        now = LocalDateTime.now(clock);
        service = new IndustryLinkService(links, new InternshipAccess(placements, users), delivery, clock,
                "http://localhost:5173/");
        when(placements.findFirstByStudentIdAndStatusOrderByIdDesc(1L, PlacementApplication.Status.APPROVED))
                .thenReturn(Optional.of(placement));
        when(placements.findWithPeopleById(100L)).thenReturn(Optional.of(placement));
        when(users.findById(1L)).thenReturn(Optional.of(data.student));
        when(users.findById(20L)).thenReturn(Optional.of(data.supervisor));
        when(users.findById(21L)).thenReturn(Optional.of(data.otherSupervisor));
        when(users.findById(40L)).thenReturn(Optional.of(data.coordinator));
        when(links.save(any(IndustryLink.class))).thenAnswer(i -> i.getArgument(0));
    }

    private void assertStatus(int expected, Executable action) {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class, action);
        assertEquals(expected, ex.getStatusCode().value());
    }

    // ---- sending a link ----

    @Test
    void theLinkIsSentToTheIndustrySupervisorAndOnlyTheHashIsStored() {
        LinkIssuedView issued = service.issueForIntern(1L);

        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(delivery).deliver(org.mockito.ArgumentMatchers.eq("karim@padmasoft.test"),
                org.mockito.ArgumentMatchers.eq("Karim Rahman"), anyString(), url.capture(), any(LocalDateTime.class));
        assertTrue(url.getValue().startsWith("http://localhost:5173/industry/"));
        String token = url.getValue().substring("http://localhost:5173/industry/".length());

        ArgumentCaptor<IndustryLink> saved = ArgumentCaptor.forClass(IndustryLink.class);
        verify(links).save(saved.capture());
        assertEquals(IndustryLinkService.sha256Hex(token), saved.getValue().getTokenHash());
        assertEquals(64, saved.getValue().getTokenHash().length());
        assertNotEquals(token, saved.getValue().getTokenHash());
        assertEquals(now.plusDays(7), saved.getValue().getExpiresAt());

        // the intern learns only where it went, never the link
        assertEquals("k***@padmasoft.test", issued.sentTo());
        assertEquals(now.plusDays(7), issued.expiresAt());
        assertNull(issued.link());
    }

    @Test
    void everyLinkIsDifferent() {
        service.issueForIntern(1L);
        ArgumentCaptor<String> url = ArgumentCaptor.forClass(String.class);
        verify(delivery).deliver(anyString(), anyString(), anyString(), url.capture(), any(LocalDateTime.class));
        assertTrue(url.getValue().length() > 60);
    }

    @Test
    void aNewLinkRevokesTheOlderOnes() {
        IndustryLink old = new IndustryLink(placement, "oldhash", data.student, now.minusDays(2), now.plusDays(5));
        when(links.findFirstByPlacementIdOrderByCreatedAtDesc(100L)).thenReturn(Optional.of(old));
        when(links.findByPlacementIdAndRevokedAtIsNull(100L)).thenReturn(List.of(old));
        service.issueForIntern(1L);
        assertNotNull(old.getRevokedAt());
        assertFalse(old.usableAt(now));
    }

    @Test
    void linksCannotBeRequestedInQuickSuccession() {
        IndustryLink recent = new IndustryLink(placement, "recent", data.student, now.minusMinutes(2), now.plusDays(7));
        when(links.findFirstByPlacementIdOrderByCreatedAtDesc(100L)).thenReturn(Optional.of(recent));
        assertStatus(429, () -> service.issueForIntern(1L));
        verify(delivery, never()).deliver(anyString(), anyString(), anyString(), anyString(), any(LocalDateTime.class));
    }

    @Test
    void internalSupervisorAndCoordinatorCanSendButAnotherSupervisorCannot() {
        service.issueForStaff(20L, 100L);
        service.issueForStaff(40L, 100L);
        assertStatus(403, () -> service.issueForStaff(21L, 100L));
    }

    @Test
    void staffSeeTheLinkAndCanCreateAnotherRightAway() {
        IndustryLink recent = new IndustryLink(placement, "recent", data.supervisor, now.minusMinutes(1), now.plusDays(7));
        when(links.findFirstByPlacementIdOrderByCreatedAtDesc(100L)).thenReturn(Optional.of(recent));
        LinkIssuedView issued = service.issueForStaff(20L, 100L);
        assertTrue(issued.link().startsWith("http://localhost:5173/industry/"));
    }

    // ---- using a link ----

    private IndustryLink linkFor(String token, LocalDateTime created, LocalDateTime expires) {
        IndustryLink link = new IndustryLink(placement, IndustryLinkService.sha256Hex(token), data.student, created, expires);
        when(links.findByTokenHash(IndustryLinkService.sha256Hex(token))).thenReturn(Optional.of(link));
        return link;
    }

    private static final String TOKEN = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";

    @Test
    void aValidTokenOpensTheLinkAndRecordsTheUse() {
        IndustryLink link = linkFor(TOKEN, now.minusDays(1), now.plusDays(6));
        assertEquals(link, service.resolve(TOKEN));
        assertEquals(now, link.getLastUsedAt());
    }

    @Test
    void unknownExpiredAndRevokedTokensAllGetTheSameAnswer() {
        assertStatus(404, () -> service.resolve(TOKEN));
        linkFor(TOKEN, now.minusDays(9), now.minusDays(2));
        assertStatus(404, () -> service.resolve(TOKEN));

        String other = TOKEN + "x";
        IndustryLink revoked = linkFor(other, now.minusDays(1), now.plusDays(6));
        revoked.revoke(now.minusHours(1));
        assertStatus(404, () -> service.resolve(other));
    }

    @Test
    void obviouslyWrongTokensAreRejectedWithoutALookup() {
        assertStatus(404, () -> service.resolve(null));
        assertStatus(404, () -> service.resolve("short"));
        verify(links, never()).findByTokenHash(anyString());
    }
}
