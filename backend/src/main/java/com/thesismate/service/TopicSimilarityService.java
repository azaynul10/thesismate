package com.thesismate.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.dto.RegisteredTopicView;
import com.thesismate.dto.SimilarMatchView;
import com.thesismate.dto.SimilarityResultView;
import com.thesismate.dto.TopicRegistrationResult;
import com.thesismate.model.AppUser;
import com.thesismate.model.GroupMember;
import com.thesismate.model.RegisteredTopic;
import com.thesismate.model.Role;
import com.thesismate.model.StudentGroup;
import com.thesismate.model.TopicPost;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.repository.GroupMemberRepository;
import com.thesismate.repository.RegisteredTopicRepository;
import com.thesismate.repository.TopicPostRepository;

/**
 * F14: research topic similarity check. A student types a title and abstract and sees the most similar topics
 * (other groups' registered topics and supervisors' F5 topic posts), ranked by TF-IDF cosine similarity.
 * It is a warning for a human to review, not plagiarism detection, so a similar topic never blocks registration.
 */
@Service
public class TopicSimilarityService {

    public static final int MAX_MATCHES = 5;
    /** Scores below this many percent are not shown (shared common words only). */
    public static final int MIN_SHOWN_PERCENT = 5;
    public static final int HIGH_PERCENT = 60;
    public static final int MEDIUM_PERCENT = 35;
    public static final int MIN_ABSTRACT_LENGTH = 30;

    private static final int EXCERPT_LENGTH = 160;

    private record Candidate(String source, String title, String body, Track track, String semester) {
    }

    private final AppUserRepository users;
    private final GroupMemberRepository members;
    private final RegisteredTopicRepository registered;
    private final TopicPostRepository posts;

    public TopicSimilarityService(AppUserRepository users, GroupMemberRepository members,
                                  RegisteredTopicRepository registered, TopicPostRepository posts) {
        this.users = users;
        this.members = members;
        this.registered = registered;
        this.posts = posts;
    }

    /** Compare a title and abstract with the existing topics. Nothing is saved. */
    @Transactional(readOnly = true)
    public SimilarityResultView check(Long userId, String title, String abstractText) {
        AppUser user = requireStudent(userId);
        String cleanTitle = cleanTitle(title);
        String cleanAbstract = cleanAbstract(abstractText);
        Long ownGroupId = members.findByMemberIdAndActiveTrue(user.getId())
                .map(m -> m.getGroup().getId()).orElse(null);
        return compare(cleanTitle, cleanAbstract, ownGroupId);
    }

    /** The group registers (or replaces) its topic. The similarity warning comes back with it. */
    @Transactional
    public TopicRegistrationResult register(Long userId, String title, String abstractText) {
        AppUser user = requireStudent(userId);
        String cleanTitle = cleanTitle(title);
        String cleanAbstract = cleanAbstract(abstractText);
        GroupMember membership = members.findByMemberIdAndActiveTrue(user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.FORBIDDEN, "Join a group first"));
        StudentGroup group = membership.getGroup();
        if (group.getStatus() != StudentGroup.Status.ACTIVE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "This group has been disbanded");
        }
        if (group.getTrack() == Track.INTERNSHIP) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Internship groups use the placement workflow, not a research topic");
        }

        SimilarityResultView similarity = compare(cleanTitle, cleanAbstract, group.getId());

        RegisteredTopic topic = registered.findByGroup_Id(group.getId()).orElse(null);
        if (topic == null) {
            topic = new RegisteredTopic(group, cleanTitle, cleanAbstract, user);
        } else {
            topic.update(cleanTitle, cleanAbstract, user);
        }
        topic = registered.save(topic);
        return new TopicRegistrationResult(toView(topic), similarity);
    }

    /** The topic registered by the caller's group, or null when there is none. */
    @Transactional(readOnly = true)
    public RegisteredTopicView mine(Long userId) {
        AppUser user = requireStudent(userId);
        return members.findByMemberIdAndActiveTrue(user.getId())
                .flatMap(m -> registered.findByGroup_Id(m.getGroup().getId()))
                .map(this::toView)
                .orElse(null);
    }

    // ---------- helpers ----------

    private SimilarityResultView compare(String title, String abstractText, Long excludeGroupId) {
        List<Candidate> candidates = new ArrayList<>();
        for (RegisteredTopic t : registered.findAllByOrderByIdAsc()) {
            if (excludeGroupId != null && t.getGroup().getId().equals(excludeGroupId)) {
                continue;
            }
            candidates.add(new Candidate("REGISTERED_TOPIC", t.getTitle(), t.getAbstractText(),
                    t.getGroup().getTrack(), t.getGroup().getSemester()));
        }
        for (TopicPost p : posts.findAll()) {
            candidates.add(new Candidate("TOPIC_POST", p.getTitle(), p.getProblemStatement(),
                    p.getTrack(), p.getSemester()));
        }
        if (candidates.isEmpty()) {
            return new SimilarityResultView(List.of(), false, 0);
        }

        List<String> documents = candidates.stream()
                .map(c -> TextSimilarity.compose(c.title(), c.body())).toList();
        double[] scores = TextSimilarity.scores(TextSimilarity.compose(title, abstractText), documents);

        List<SimilarMatchView> ranked = new ArrayList<>();
        for (int i = 0; i < candidates.size(); i++) {
            int percent = (int) Math.round(scores[i] * 100);
            if (percent < MIN_SHOWN_PERCENT) {
                continue;
            }
            Candidate c = candidates.get(i);
            ranked.add(new SimilarMatchView(c.source(), c.title(), excerpt(c.body()), c.track(), c.semester(),
                    percent, levelOf(percent)));
        }
        ranked.sort(Comparator.comparingInt(SimilarMatchView::scorePercent).reversed());
        List<SimilarMatchView> top = ranked.size() > MAX_MATCHES ? ranked.subList(0, MAX_MATCHES) : ranked;
        boolean warning = top.stream().anyMatch(m -> m.scorePercent() >= MEDIUM_PERCENT);
        return new SimilarityResultView(List.copyOf(top), warning, candidates.size());
    }

    static String levelOf(int percent) {
        if (percent >= HIGH_PERCENT) {
            return "HIGH";
        }
        return percent >= MEDIUM_PERCENT ? "MEDIUM" : "LOW";
    }

    private String excerpt(String body) {
        String text = body == null ? "" : body.trim().replaceAll("\\s+", " ");
        return text.length() <= EXCERPT_LENGTH ? text : text.substring(0, EXCERPT_LENGTH).trim() + "...";
    }

    private String cleanTitle(String title) {
        String t = title == null ? "" : title.trim();
        if (t.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title is required");
        }
        if (t.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Title must be at most 200 characters");
        }
        return t;
    }

    private String cleanAbstract(String abstractText) {
        String a = abstractText == null ? "" : abstractText.trim();
        if (a.length() < MIN_ABSTRACT_LENGTH) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "The abstract must be at least " + MIN_ABSTRACT_LENGTH + " characters");
        }
        if (a.length() > 3000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Abstract must be at most 3000 characters");
        }
        return a;
    }

    private AppUser requireStudent(Long userId) {
        AppUser user = users.findById(userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Not logged in"));
        if (user.getRole() != Role.STUDENT) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Only students can use the topic similarity check");
        }
        return user;
    }

    private RegisteredTopicView toView(RegisteredTopic t) {
        return new RegisteredTopicView(t.getId(), t.getGroup().getId(), t.getTitle(), t.getAbstractText(),
                t.getUpdatedAt());
    }
}
