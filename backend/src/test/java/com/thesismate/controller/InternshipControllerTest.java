package com.thesismate.controller;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.InternshipDtos.WeightsView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.IndustryLinkService;
import com.thesismate.service.InternshipEvaluationService;
import com.thesismate.service.LogbookService;

@WebMvcTest(controllers = InternshipController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class InternshipControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private LogbookService logbook;
    @MockitoBean private IndustryLinkService links;
    @MockitoBean private InternshipEvaluationService evaluation;
    @MockitoBean private AppUserRepository users;

    @BeforeEach
    void setUp() {
        AppUser coordinator = new AppUser("coordinator@thesismate.test", "Coordinator", Role.COORDINATOR, "pw", null);
        ReflectionTestUtils.setField(coordinator, "id", 40L);
        when(users.findByEmail("coordinator@thesismate.test")).thenReturn(Optional.of(coordinator));
    }

    @Test
    void logbookNeedsLogin() throws Exception {
        mvc.perform(get("/api/internship/logbook")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student4@thesismate.test", roles = "STUDENT")
    void studentsCannotUseSupervisorOrCoordinatorEndpoints() throws Exception {
        mvc.perform(get("/api/supervisor/internships")).andExpect(status().isForbidden());
        mvc.perform(get("/api/coordinator/evaluation-weights")).andExpect(status().isForbidden());
        mvc.perform(put("/api/supervisor/internships/1/mark").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"mark\":80}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "supervisor1@thesismate.test", roles = "SUPERVISOR")
    void supervisorsCannotSetTheWeights() throws Exception {
        mvc.perform(put("/api/coordinator/evaluation-weights").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"internalWeight\":70,\"industryWeight\":30}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "coordinator@thesismate.test", roles = "COORDINATOR")
    void coordinatorReadsAndChangesTheWeights() throws Exception {
        WeightsView view = new WeightsView(70, 30, "Coordinator", java.time.LocalDateTime.of(2026, 12, 11, 10, 0));
        when(evaluation.currentWeights()).thenReturn(view);
        when(evaluation.updateWeights(40L, 70, 30)).thenReturn(view);
        mvc.perform(get("/api/coordinator/evaluation-weights"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.internalWeight").value(70));
        mvc.perform(put("/api/coordinator/evaluation-weights").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"internalWeight\":70,\"industryWeight\":30}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.industryWeight").value(30));
    }

    @Test
    @WithMockUser(username = "coordinator@thesismate.test", roles = "COORDINATOR")
    void weightsAreValidated() throws Exception {
        mvc.perform(put("/api/coordinator/evaluation-weights").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"internalWeight\":150,\"industryWeight\":-50}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "coordinator@thesismate.test", roles = "COORDINATOR")
    void coordinatorSeesTheInternshipResults() throws Exception {
        when(evaluation.forCommittee()).thenReturn(List.of());
        mvc.perform(get("/api/coordinator/internships")).andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "student4@thesismate.test", roles = "STUDENT")
    void logbookEntriesAreValidated() throws Exception {
        mvc.perform(put("/api/internship/logbook/weeks/1").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"tasks\":\"\",\"hours\":200,\"learning\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
