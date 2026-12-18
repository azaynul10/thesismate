package com.thesismate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.PeerEvaluationDtos.RoundView;
import com.thesismate.dto.PeerEvaluationDtos.SubmitRequest;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.PeerEvaluationService;

@WebMvcTest(controllers = PeerEvaluationController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class PeerEvaluationControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private PeerEvaluationService service;
    @MockitoBean private AppUserRepository users;

    @BeforeEach
    void setUp() {
        AppUser student = new AppUser("student1@thesismate.test", "Student 1", Role.STUDENT, "pw", "20000001");
        ReflectionTestUtils.setField(student, "id", 1L);
        when(users.findByEmail("student1@thesismate.test")).thenReturn(Optional.of(student));
        AppUser supervisor = new AppUser("supervisor1@thesismate.test", "Supervisor 1", Role.SUPERVISOR, "pw", null);
        ReflectionTestUtils.setField(supervisor, "id", 20L);
        when(users.findByEmail("supervisor1@thesismate.test")).thenReturn(Optional.of(supervisor));
    }

    private static final String BODY =
            "{\"ratings\":[{\"rateeId\":2,\"contribution\":4,\"reliability\":5,\"communication\":3,\"quality\":4}]}";

    @Test
    void everythingNeedsLogin() throws Exception {
        mvc.perform(get("/api/groups/10/peer-evaluation")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/supervisor/peer-evaluation")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void studentsCannotOpenTheSupervisorResults() throws Exception {
        mvc.perform(get("/api/supervisor/peer-evaluation")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "supervisor1@thesismate.test", roles = "SUPERVISOR")
    void supervisorsGetTheAggregatesOfTheirGroups() throws Exception {
        when(service.forSupervisor(20L)).thenReturn(List.of());
        mvc.perform(get("/api/supervisor/peer-evaluation"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void membersSubmitRatings() throws Exception {
        RoundView round = new RoundView(100L, "Milestone 1", null, true, true, false, "You have rated all your teammates",
                List.of());
        when(service.submit(eq(1L), eq(100L), any(SubmitRequest.class))).thenReturn(round);
        mvc.perform(post("/api/milestones/100/peer-ratings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.milestoneId").value(100));
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void scoresOutsideOneToFiveAreRejected() throws Exception {
        String bad = "{\"ratings\":[{\"rateeId\":2,\"contribution\":6,\"reliability\":5,\"communication\":3,\"quality\":4}]}";
        mvc.perform(post("/api/milestones/100/peer-ratings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void anEmptySubmissionIsRejected() throws Exception {
        mvc.perform(post("/api/milestones/100/peer-ratings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"ratings\":[]}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void aMissingScoreIsRejected() throws Exception {
        String bad = "{\"ratings\":[{\"rateeId\":2,\"contribution\":4,\"reliability\":5,\"communication\":3}]}";
        mvc.perform(post("/api/milestones/100/peer-ratings").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(bad))
                .andExpect(status().isBadRequest());
    }
}
