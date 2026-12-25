package com.thesismate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.AnalyticsDtos.AnalyticsView;
import com.thesismate.dto.AnalyticsDtos.Totals;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AnalyticsPdfWriter;
import com.thesismate.service.AnalyticsService;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;

@WebMvcTest(controllers = AnalyticsController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AnalyticsService service;

    @MockitoBean
    private AnalyticsPdfWriter pdfWriter;

    @MockitoBean
    private AppUserRepository users;

    @Test
    void anonymousUsersGet401() throws Exception {
        mvc.perform(get("/api/coordinator/analytics").param("semester", "Fall 2026")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(roles = "SUPERVISOR")
    void onlyTheCoordinatorSeesAnalytics() throws Exception {
        for (String path : List.of("", "/pdf", "/semesters")) {
            mvc.perform(get("/api/coordinator/analytics" + path).param("semester", "Fall 2026"))
                    .andExpect(status().isForbidden());
        }
        verifyNoInteractions(service, pdfWriter);
    }

    @Test
    @WithMockUser(roles = "COORDINATOR")
    void theCoordinatorReadsAndDownloads() throws Exception {
        when(service.analytics("Fall 2026")).thenReturn(new AnalyticsView("Fall 2026", LocalDateTime.of(2026, 12, 1, 9, 0),
                new Totals(4, 9, 1, 2, null), List.of(), List.of(), List.of(), List.of(), List.of()));
        when(pdfWriter.write(any())).thenReturn(new byte[] {1, 2, 3});
        mvc.perform(get("/api/coordinator/analytics").param("semester", "Fall 2026")).andExpect(status().isOk())
                .andExpect(jsonPath("$.totals.activeGroups").value(4));
        mvc.perform(get("/api/coordinator/analytics/pdf").param("semester", "Fall 2026")).andExpect(status().isOk())
                .andExpect(content().contentType(MediaType.APPLICATION_PDF))
                .andExpect(header().string("Content-Disposition", "attachment; filename=\"thesismate-fall-2026.pdf\""))
                .andExpect(content().bytes(new byte[] {1, 2, 3}));
        mvc.perform(get("/api/coordinator/analytics")).andExpect(status().isBadRequest());
    }
}
