package com.thesismate.service;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.ReviewMessageRequest;
import com.thesismate.dto.ReviewMessageView;
import com.thesismate.dto.ReviewThreadRequest;
import com.thesismate.dto.ReviewThreadView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Report;
import com.thesismate.model.ReportStatus;
import com.thesismate.model.ReportVersion;
import com.thesismate.model.ReviewMessage;
import com.thesismate.model.ReviewThread;
import com.thesismate.model.ReviewThreadStatus;
import com.thesismate.repository.ReportVersionRepository;
import com.thesismate.repository.ReviewMessageRepository;
import com.thesismate.repository.ReviewThreadRepository;
import com.thesismate.service.GroupAccessService.Access;
import com.thesismate.service.GroupAccessService.Viewer;

/**
 * F12: structured supervisor review of a report version.
 * The allocated supervisor opens threads on sections, resolves them or requests a revision.
 * Group members and the supervisor reply. Access checks come from GroupAccessService.
 */
@Service
public class ReviewService {

    private final ReportVersionRepository versions;
    private final ReviewThreadRepository threads;
    private final ReviewMessageRepository messages;
    private final GroupAccessService access;

    public ReviewService(ReportVersionRepository versions, ReviewThreadRepository threads,
                         ReviewMessageRepository messages, GroupAccessService access) {
        this.versions = versions;
        this.threads = threads;
        this.messages = messages;
        this.access = access;
    }

    /** Members, the allocated supervisor and the coordinator may read the threads of a version. */
    @Transactional(readOnly = true)
    public List<ReviewThreadView> list(Long userId, Long versionId) {
        ReportVersion version = requireVersion(versionId);
        access.requireReadAccess(userId, version.getReport().getGroup().getId());
        return threads.findByReportVersion_IdOrderByCreatedAtAsc(versionId).stream().map(this::toView).toList();
    }

    @Transactional
    public ReviewThreadView open(Long userId, Long versionId, ReviewThreadRequest request) {
        ReportVersion version = requireVersion(versionId);
        Report report = version.getReport();
        Access a = access.requireAllocatedSupervisor(userId, report.getGroup().getId());
        access.requireActive(a.group());
        requireNotLocked(report);
        String label = request.sectionLabel() == null ? "" : request.sectionLabel().trim();
        String body = request.body() == null ? "" : request.body().trim();
        if (label.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Section is required");
        }
        if (body.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Comment is required");
        }
        if (request.pageNumber() != null && request.pageNumber() < 1) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must be 1 or more");
        }
        ReviewThread thread = threads.save(new ReviewThread(version, label, request.pageNumber(), a.user()));
        messages.save(new ReviewMessage(thread, a.user(), body));
        return toView(thread);
    }

    /** A member or the allocated supervisor replies. The coordinator can read but not write. */
    @Transactional
    public ReviewThreadView reply(Long userId, Long threadId, ReviewMessageRequest request) {
        ReviewThread thread = requireThread(threadId);
        Report report = thread.getReportVersion().getReport();
        Access a = access.requireReadAccess(userId, report.getGroup().getId());
        if (a.viewer() == Viewer.COORDINATOR) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only the group and its supervisor can reply");
        }
        access.requireActive(a.group());
        if (thread.getStatus() == ReviewThreadStatus.RESOLVED) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This thread is resolved");
        }
        String body = request.body() == null ? "" : request.body().trim();
        if (body.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Comment is required");
        }
        messages.save(new ReviewMessage(thread, a.user(), body));
        return toView(thread);
    }

    /** The supervisor marks an open thread as resolved. */
    @Transactional
    public ReviewThreadView resolve(Long userId, Long threadId) {
        ReviewThread thread = requireThread(threadId);
        Access a = access.requireAllocatedSupervisor(userId, thread.getReportVersion().getReport().getGroup().getId());
        access.requireActive(a.group());
        requireOpen(thread);
        thread.close(ReviewThreadStatus.RESOLVED, a.user());
        return toView(threads.save(thread));
    }

    /** The supervisor closes the thread and sets the report to REVISION_REQUIRED so the group uploads a new version. */
    @Transactional
    public ReviewThreadView requestRevision(Long userId, Long threadId) {
        ReviewThread thread = requireThread(threadId);
        Report report = thread.getReportVersion().getReport();
        Access a = access.requireAllocatedSupervisor(userId, report.getGroup().getId());
        access.requireActive(a.group());
        requireNotLocked(report);
        requireOpen(thread);
        thread.close(ReviewThreadStatus.REVISION_REQUESTED, a.user());
        report.changeStatus(ReportStatus.REVISION_REQUIRED);
        return toView(threads.save(thread));
    }

    private ReportVersion requireVersion(Long versionId) {
        return versions.findById(versionId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Report version not found"));
    }

    private ReviewThread requireThread(Long threadId) {
        return threads.findById(threadId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Review thread not found"));
    }

    private void requireNotLocked(Report report) {
        if (report.isLocked()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This report is approved and can no longer be reviewed");
        }
    }

    private void requireOpen(ReviewThread thread) {
        if (!thread.isOpen()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "This thread is already closed");
        }
    }

    private ReviewThreadView toView(ReviewThread t) {
        List<ReviewMessageView> list = messages.findByThread_IdOrderByCreatedAtAscIdAsc(t.getId()).stream()
                .map(m -> new ReviewMessageView(m.getId(), m.getAuthor().getFullName(), m.getAuthor().getRole(),
                        m.getBody(), m.getCreatedAt()))
                .toList();
        AppUser closedBy = t.getClosedBy();
        return new ReviewThreadView(t.getId(), t.getReportVersion().getId(), t.getSectionLabel(), t.getPageNumber(),
                t.getStatus(), t.getCreatedBy().getFullName(), t.getCreatedAt(),
                closedBy == null ? null : closedBy.getFullName(), t.getClosedAt(), list);
    }
}
