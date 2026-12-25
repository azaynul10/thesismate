package com.thesismate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
import com.thesismate.dto.EvaluationDtos.CoordinatorEvaluationView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.EvaluationService;

@WebMvcTest(controllers = EvaluationController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class EvaluationControllerTest {

    private static final String PANEL = "{\"groupId\":10,\"phase\":\"PRE_THESIS_1\",\"evaluatorIds\":[30,31]}";

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private EvaluationService service;

    @MockitoBean
    private AppUserRepository users;

    @BeforeEach
    void setUp() {
        add("student@t.test", 5L, Role.STUDENT);
        add("eval@t.test", 30L, Role.EVALUATOR);
        add("coord@t.test", 40L, Role.COORDINATOR);
    }

    private void add(String email, long id, Role role) {
        AppUser u = new AppUser(email, "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        when(users.findByEmail(email)).thenReturn(Optional.of(u));
    }

    @Test
    void anonymousUsersGet401() throws Exception {
        mvc.perform(get("/api/evaluations/mine")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/groups/10/evaluations")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "eval@t.test", roles = "EVALUATOR")
    void evaluatorsCannotManagePanels() throws Exception {
        mvc.perform(get("/api/coordinator/evaluation-panels")).andExpect(status().isForbidden());
        mvc.perform(post("/api/coordinator/evaluation-panels").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PANEL)).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "coord@t.test", roles = "COORDINATOR")
    void coordinatorOpensAndChangesPanels() throws Exception {
        when(service.coordinatorView()).thenReturn(new CoordinatorEvaluationView(2, 5, List.of(), List.of(), List.of()));
        mvc.perform(get("/api/coordinator/evaluation-panels")).andExpect(status().isOk())
                .andExpect(jsonPath("$.minEvaluators").value(2));
        mvc.perform(post("/api/coordinator/evaluation-panels").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(PANEL)).andExpect(status().isCreated());
        verify(service).createPanel(eq(40L), any());
        mvc.perform(put("/api/coordinator/evaluation-panels/7/evaluators").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"evaluatorIds\":[30,21]}")).andExpect(status().isOk());
        verify(service).changeEvaluators(7L, List.of(30L, 21L));
        mvc.perform(post("/api/coordinator/evaluation-panels").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"groupId\":10,\"phase\":\"PRE_THESIS_1\",\"evaluatorIds\":[]}")).andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "eval@t.test", roles = "EVALUATOR")
    void evaluatorSubmitsAsThemselves() throws Exception {
        mvc.perform(post("/api/evaluations/7/scores").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"points\":{\"problem\":10},\"convinced\":true}")).andExpect(status().isOk());
        verify(service).submit(eq(30L), eq(7L), any());
        mvc.perform(post("/api/evaluations/7/scores").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"points\":{\"problem\":10}}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.convinced").exists());
    }

    @Test
    @WithMockUser(username = "student@t.test", roles = "STUDENT")
    void studentsReadOnlyThroughTheirGroup() throws Exception {
        mvc.perform(get("/api/groups/10/evaluations")).andExpect(status().isOk());
        verify(service).groupResults(5L, 10L);
        mvc.perform(get("/api/supervisor/evaluations")).andExpect(status().isForbidden());
    }
}
