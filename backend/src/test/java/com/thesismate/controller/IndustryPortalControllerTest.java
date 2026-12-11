package com.thesismate.controller;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.when;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.InternshipDtos.PortalView;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.IndustryPortalService;

/** F22: the industry supervisor has no account, so these calls must work with no login and no CSRF token. */
@WebMvcTest(controllers = IndustryPortalController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class IndustryPortalControllerTest {

    private static final String TOKEN = "abcdefghijklmnopqrstuvwxyz0123456789ABCDEFG";

    @Autowired private MockMvc mvc;
    @MockitoBean private IndustryPortalService portal;
    @MockitoBean private AppUserRepository users;

    private PortalView view() {
        return new PortalView("Student 4", "Padma Soft Ltd", "Backend intern", LocalDate.of(2026, 11, 2),
                LocalDate.of(2026, 12, 6), "Karim Rahman", LocalDateTime.of(2026, 12, 18, 10, 0), List.of(),
                false, null, true, "You can submit the final evaluation now.");
    }

    @Test
    void theLinkOpensWithoutLoggingIn() throws Exception {
        when(portal.view(TOKEN)).thenReturn(view());
        mvc.perform(get("/api/public/industry/" + TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.studentName").value("Student 4"))
                .andExpect(jsonPath("$.canEvaluate").value(true));
    }

    @Test
    void verifyingWorksWithoutLoginAndWithoutACsrfToken() throws Exception {
        when(portal.verify(TOKEN, 5L)).thenReturn(view());
        mvc.perform(post("/api/public/industry/" + TOKEN + "/entries/5/verify"))
                .andExpect(status().isOk());
    }

    @Test
    void anInvalidOrExpiredLinkIsNotFound() throws Exception {
        when(portal.view("bad-token")).thenThrow(new ResponseStatusException(HttpStatus.NOT_FOUND,
                "This link is not valid or has expired"));
        mvc.perform(get("/api/public/industry/bad-token"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("This link is not valid or has expired"));
    }

    @Test
    void theEvaluationIsValidated() throws Exception {
        mvc.perform(post("/api/public/industry/" + TOKEN + "/evaluation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technical\":9,\"communication\":3,\"professionalism\":3,\"initiative\":3}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void aValidEvaluationIsAccepted() throws Exception {
        when(portal.submitEvaluation(org.mockito.ArgumentMatchers.eq(TOKEN),
                org.mockito.ArgumentMatchers.any())).thenReturn(view());
        mvc.perform(post("/api/public/industry/" + TOKEN + "/evaluation")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"technical\":5,\"communication\":4,\"professionalism\":4,\"initiative\":3,"
                                + "\"comment\":\"Good\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void otherApiPathsStillNeedLogin() throws Exception {
        mvc.perform(get("/api/internship/logbook")).andExpect(status().isUnauthorized());
    }
}
