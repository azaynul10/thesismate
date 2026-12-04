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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.CompanyView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.PlacementService;

@WebMvcTest(controllers = PlacementController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class PlacementControllerTest {

    @Autowired private MockMvc mvc;
    @MockitoBean private PlacementService service;
    @MockitoBean private AppUserRepository users;

    @BeforeEach
    void setUp() {
        AppUser student = new AppUser("student4@thesismate.test", "Student 4", Role.STUDENT, "pw", "20000004");
        ReflectionTestUtils.setField(student, "id", 1L);
        when(users.findByEmail("student4@thesismate.test")).thenReturn(Optional.of(student));
    }

    @Test
    void companyListNeedsLogin() throws Exception {
        mvc.perform(get("/api/companies")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "student4@thesismate.test", roles = "STUDENT")
    void studentSeesApprovedCompanies() throws Exception {
        when(service.approvedCompanies()).thenReturn(List.of(
                new CompanyView(7L, "Padma Soft Ltd", null, "Dhaka", "Software", "Apps", true)));
        mvc.perform(get("/api/companies"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("Padma Soft Ltd"));
    }

    @Test
    @WithMockUser(username = "student4@thesismate.test", roles = "STUDENT")
    void studentCannotUseChairpersonEndpoints() throws Exception {
        mvc.perform(get("/api/chairperson/placements")).andExpect(status().isForbidden());
        mvc.perform(post("/api/chairperson/placements/1/reject").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"no\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "supervisor1@thesismate.test", roles = "SUPERVISOR")
    void supervisorCannotDecidePlacements() throws Exception {
        mvc.perform(post("/api/chairperson/placements/1/approve").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"supervisorId\":20,\"role\":\"SUPERVISOR\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "chairperson@thesismate.test", roles = "CHAIRPERSON")
    void rejectWithoutReasonIsAValidationError() throws Exception {
        mvc.perform(post("/api/chairperson/placements/1/reject").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"reason\":\"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.reason").exists());
    }

    @Test
    @WithMockUser(username = "student4@thesismate.test", roles = "STUDENT")
    void invalidIndustrySupervisorEmailIsRejected() throws Exception {
        mvc.perform(post("/api/placements").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"companyId":7,"jobRole":"Backend intern","startDate":"2027-01-10",
                                 "endDate":"2027-04-10","industrySupervisorName":"Rahim",
                                 "industrySupervisorEmail":"not-an-email"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.industrySupervisorEmail").exists());
    }
}
