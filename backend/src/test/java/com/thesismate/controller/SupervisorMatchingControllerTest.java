package com.thesismate.controller;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.MatchResultView;
import com.thesismate.dto.SupervisorMatchView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.model.Track;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.SupervisorMatchingService;

@WebMvcTest(controllers = SupervisorMatchingController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class SupervisorMatchingControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private SupervisorMatchingService service;
    @MockitoBean private AppUserRepository users;

    private void student() {
        AppUser u = new AppUser("student1@thesismate.test", "Student 1", Role.STUDENT, "pw", "20000001");
        ReflectionTestUtils.setField(u, "id", 1L);
        when(users.findByEmail("student1@thesismate.test")).thenReturn(Optional.of(u));
    }

    @Test
    void matchesNeedLogin() throws Exception {
        mvc.perform(get("/api/groups/10/matches")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void commaSeparatedInterestsAreBoundAndTheBreakdownIsReturned() throws Exception {
        student();
        SupervisorMatchView top = new SupervisorMatchView(1, 20L, 1L, "Dr. Alam", "07A-01C",
                List.of("Machine Learning", "NLP"), List.of("Machine Learning", "NLP"), 2, 1, 1, 75,
                List.of(new SupervisorMatchView.ScorePart("Interest match", 0.5, 1.0, 50.0, "Matches 2 of 2 interests")));
        when(service.match(1L, 10L, List.of("Machine Learning", "NLP"))).thenReturn(new MatchResultView(
                10L, Track.THESIS, "Spring 2027", List.of("Machine Learning", "NLP"),
                SupervisorMatchingService.FORMULA, List.of(top), List.of()));

        mvc.perform(get("/api/groups/10/matches").param("interests", "Machine Learning,NLP"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ranked[0].fullName").value("Dr. Alam"))
                .andExpect(jsonPath("$.ranked[0].score").value(75))
                .andExpect(jsonPath("$.ranked[0].breakdown[0].points").value(50.0))
                .andExpect(jsonPath("$.formula").exists());
    }

    @Test
    @WithMockUser(username = "student1@thesismate.test", roles = "STUDENT")
    void outsiderGets403FromTheService() throws Exception {
        student();
        when(service.match(1L, 99L, null))
                .thenThrow(new ResponseStatusException(HttpStatus.FORBIDDEN, "You do not have access to this group"));
        mvc.perform(get("/api/groups/99/matches"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message").value("You do not have access to this group"));
    }
}
