package com.thesismate.controller;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.TopicPostView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.TopicBoardService;

@WebMvcTest(controllers = TopicBoardController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class TopicBoardControllerTest {

    private static final String POST_JSON = """
            {"track":"THESIS","semester":"Spring 2027","title":"Bangla NLP",
             "problemStatement":"Build a QA dataset","prerequisites":"Python",
             "positions":2,"deadline":"2027-01-15"}""";

    @Autowired private MockMvc mvc;
    @MockitoBean private TopicBoardService service;
    @MockitoBean private AppUserRepository users;

    @BeforeEach
    void setUp() {
        user(1L, "student1@thesismate.test", Role.STUDENT);
        user(20L, "supervisor1@thesismate.test", Role.SUPERVISOR);
    }

    private void user(long id, String email, Role role) {
        AppUser u = new AppUser(email, "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        when(users.findByEmail(email)).thenReturn(Optional.of(u));
    }

    private TopicPostView card() {
        return new TopicPostView(5L, 20L, "Supervisor 1", Track.THESIS, "Spring 2027", "Bangla NLP",
                "Build a QA dataset", "Python", 2, 0, 2, 0, LocalDate.of(2027, 1, 15), "OPEN", List.of());
    }

    @Test
    void boardNeedsLogin() throws Exception {
        mvc.perform(get("/api/topic-posts").param("semester", "Spring 2027"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void studentSeesTheBoard() throws Exception {
        when(service.board(1L, "Spring 2027", Track.THESIS, true)).thenReturn(List.of(card()));
        mvc.perform(get("/api/topic-posts").param("semester", "Spring 2027")
                        .param("track", "THESIS").param("openOnly", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("Bangla NLP"))
                .andExpect(jsonPath("$[0].remainingPositions").value(2))
                .andExpect(jsonPath("$[0].status").value("OPEN"));
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void studentCannotCreatePosts() throws Exception {
        mvc.perform(post("/api/supervisor/topic-posts").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(POST_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "supervisor1@thesismate.test", roles = "SUPERVISOR")
    void supervisorCreatesPost() throws Exception {
        when(service.create(eq(20L), any())).thenReturn(card());
        mvc.perform(post("/api/supervisor/topic-posts").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(POST_JSON))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(5));
    }

    @Test
    @WithMockUser(username = "supervisor1@thesismate.test", roles = "SUPERVISOR")
    void createWithoutCsrfIsRejected() throws Exception {
        mvc.perform(post("/api/supervisor/topic-posts")
                        .contentType(MediaType.APPLICATION_JSON).content(POST_JSON))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "supervisor1@thesismate.test", roles = "SUPERVISOR")
    void invalidPostIsAValidationError() throws Exception {
        mvc.perform(post("/api/supervisor/topic-posts").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(POST_JSON.replace("\"positions\":2", "\"positions\":0")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.positions").exists());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void applyWithBlankPitchIsAValidationError() throws Exception {
        mvc.perform(post("/api/topic-posts/5/apply").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"pitch\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }
}
