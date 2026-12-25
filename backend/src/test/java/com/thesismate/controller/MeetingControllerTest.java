package com.thesismate.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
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
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import com.thesismate.config.SecurityConfig;
import com.thesismate.dto.MeetingDtos.GroupMeetingsView;
import com.thesismate.dto.MeetingDtos.SupervisorMeetingsView;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;
import com.thesismate.service.MeetingService;

@WebMvcTest(controllers = MeetingController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class MeetingControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private MeetingService service;

    @MockitoBean
    private AppUserRepository users;

    @BeforeEach
    void setUp() {
        when(users.findByEmail("student@t.test")).thenReturn(Optional.of(person(5L, Role.STUDENT)));
        when(users.findByEmail("sup@t.test")).thenReturn(Optional.of(person(20L, Role.SUPERVISOR)));
    }

    private AppUser person(long id, Role role) {
        AppUser u = new AppUser("u" + id + "@t.test", "User " + id, role, "pw", null);
        ReflectionTestUtils.setField(u, "id", id);
        return u;
    }

    @Test
    void anonymousUsersGet401() throws Exception {
        mvc.perform(get("/api/groups/10/meetings")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/supervisor/meeting-slots")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "student@t.test", roles = "STUDENT")
    void studentsCannotPublishSlotsOrWriteMinutes() throws Exception {
        mvc.perform(get("/api/supervisor/meeting-slots")).andExpect(status().isForbidden());
        mvc.perform(delete("/api/supervisor/meeting-slots/1").with(csrf())).andExpect(status().isForbidden());
        mvc.perform(post("/api/supervisor/meetings/1/minutes").with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"minutes\":\"x\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "student@t.test", roles = "STUDENT")
    void studentReadsAndBooks() throws Exception {
        when(service.groupOverview(5L, 10L)).thenReturn(new GroupMeetingsView(10L, true, null, 24, List.of(), List.of()));
        mvc.perform(get("/api/groups/10/meetings")).andExpect(status().isOk())
                .andExpect(jsonPath("$.noticeHours").value(24)).andExpect(jsonPath("$.canBook").value(true));
        mvc.perform(post("/api/groups/10/meetings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"slotId\":1,\"agenda\":\"Chapter 2\"}")).andExpect(status().isCreated());
        verify(service).book(eq(5L), eq(10L), any());
    }

    @Test
    @WithMockUser(username = "student@t.test", roles = "STUDENT")
    void badInputIsRefusedBeforeTheService() throws Exception {
        mvc.perform(post("/api/groups/10/meetings").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"agenda\":\" \"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.slotId").exists())
                .andExpect(jsonPath("$.fieldErrors.agenda").exists());
        mvc.perform(post("/api/meetings/3/cancel").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"\"}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/meetings/3/cancel").contentType(MediaType.APPLICATION_JSON)
                .content("{\"reason\":\"no csrf token\"}")).andExpect(status().isForbidden());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "student@t.test", roles = "STUDENT")
    void aRuleViolationKeepsItsMessage() throws Exception {
        when(service.reschedule(5L, 3L, 4L))
                .thenThrow(new ResponseStatusException(HttpStatus.CONFLICT, "Too late to move"));
        mvc.perform(post("/api/meetings/3/reschedule").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"slotId\":4}")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Too late to move"));
    }

    @Test
    @WithMockUser(username = "sup@t.test", roles = "SUPERVISOR")
    void supervisorPublishesWithdrawsAndRecordsMinutes() throws Exception {
        when(service.supervisorOverview(20L)).thenReturn(new SupervisorMeetingsView(24, List.of()));
        mvc.perform(get("/api/supervisor/meeting-slots")).andExpect(status().isOk());
        mvc.perform(post("/api/supervisor/meeting-slots").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\"2027-01-10T10:00\",\"durationMinutes\":30,\"location\":\"UB80601\"}"))
                .andExpect(status().isCreated());
        mvc.perform(post("/api/supervisor/meeting-slots").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"startsAt\":\"2027-01-10T10:00\",\"durationMinutes\":5,\"location\":\"UB80601\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(delete("/api/supervisor/meeting-slots/7").with(csrf())).andExpect(status().isNoContent());
        verify(service).withdrawSlot(20L, 7L);
        mvc.perform(post("/api/supervisor/meetings/3/minutes").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"minutes\":\"Agreed\",\"actions\":[{\"description\":\"\"}]}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/supervisor/meetings/3/minutes").with(csrf()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"minutes\":\"Agreed\"}")).andExpect(status().isOk());
    }
}
