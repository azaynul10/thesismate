package com.thesismate.controller;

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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.thesismate.config.SecurityConfig;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.SupervisorRatingService;

@WebMvcTest(controllers = SupervisorRatingController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class SupervisorRatingControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private SupervisorRatingService service;
    @MockitoBean private AppUserRepository users;

    @BeforeEach
    void setUp() {
        AppUser u = new AppUser("student1@thesismate.test", "Student 1", Role.STUDENT, "pw", "20000001");
        ReflectionTestUtils.setField(u, "id", 1L);
        when(users.findByEmail("student1@thesismate.test")).thenReturn(Optional.of(u));
    }

    @Test
    void summaryNeedsLogin() throws Exception {
        mvc.perform(get("/api/ratings/supervisors/20")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void scoreAboveFiveIsAValidationError() throws Exception {
        mvc.perform(post("/api/ratings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocationId\":100,\"score\":6}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.score").exists());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void ratingWithoutCsrfIsRejected() throws Exception {
        mvc.perform(post("/api/ratings").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"allocationId\":100,\"score\":5}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void studentCannotModerate() throws Exception {
        mvc.perform(get("/api/coordinator/ratings")).andExpect(status().isForbidden());
        mvc.perform(post("/api/coordinator/ratings/7/hide").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "coordinator@thesismate.test", roles = "COORDINATOR")
    void hideWithoutReasonIsAValidationError() throws Exception {
        mvc.perform(post("/api/coordinator/ratings/7/hide").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
    }
}
