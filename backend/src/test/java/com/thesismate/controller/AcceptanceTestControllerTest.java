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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.thesismate.config.SecurityConfig;
import com.thesismate.model.AppUser;
import com.thesismate.model.Role;
import com.thesismate.repository.AppUserRepository;
import com.thesismate.service.AcceptanceTestService;
import com.thesismate.service.AppUserDetailsService;
import com.thesismate.service.AuthService;

@WebMvcTest(controllers = AcceptanceTestController.class)
@Import({SecurityConfig.class, AuthService.class, AppUserDetailsService.class, GlobalExceptionHandler.class})
class AcceptanceTestControllerTest {

    @Autowired
    private MockMvc mvc;

    @MockitoBean
    private AcceptanceTestService service;

    @MockitoBean
    private AppUserRepository users;

    @BeforeEach
    void setUp() {
        AppUser u = new AppUser("me@t.test", "Me", Role.STUDENT, "pw", null);
        ReflectionTestUtils.setField(u, "id", 5L);
        when(users.findByEmail("me@t.test")).thenReturn(Optional.of(u));
    }

    private static MockHttpServletRequestBuilder json(MockHttpServletRequestBuilder request, String body) {
        return request.with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body);
    }

    @Test
    void anonymousUsersGet401() throws Exception {
        mvc.perform(get("/api/groups/10/acceptance-tests")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/demos/mine")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    @WithMockUser(username = "me@t.test", roles = "STUDENT")
    void routesReachTheServiceAsTheLoggedInUser() throws Exception {
        mvc.perform(get("/api/groups/10/acceptance-tests")).andExpect(status().isOk());
        verify(service).overview(5L, 10L);
        mvc.perform(json(post("/api/groups/10/requirements"), "{\"title\":\"Login\"}")).andExpect(status().isCreated());
        mvc.perform(json(post("/api/requirements/3/test-cases"),
                "{\"title\":\"T\",\"steps\":\"S\",\"expectedResult\":\"E\"}")).andExpect(status().isCreated());
        verify(service).addTestCase(eq(5L), eq(3L), any());
        mvc.perform(delete("/api/test-cases/4").with(csrf())).andExpect(status().isNoContent());
        verify(service).deleteTestCase(5L, 4L);
        mvc.perform(json(post("/api/groups/10/demos"),
                "{\"phase\":\"FINAL\",\"scheduledAt\":\"2027-01-10T10:00\",\"location\":\"Lab\"}")).andExpect(status().isCreated());
        mvc.perform(json(put("/api/demos/7/results/4"), "{\"passed\":false,\"notes\":\"Broken\"}")).andExpect(status().isOk());
        verify(service).mark(eq(5L), eq(7L), eq(4L), any());
        mvc.perform(post("/api/demos/7/complete").with(csrf())).andExpect(status().isOk());
        verify(service).complete(5L, 7L);
    }

    @Test
    @WithMockUser(username = "me@t.test", roles = "STUDENT")
    void badInputIsRefusedBeforeTheService() throws Exception {
        mvc.perform(json(post("/api/requirements/3/test-cases"), "{\"title\":\"\"}")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors.title").exists())
                .andExpect(jsonPath("$.fieldErrors.steps").exists())
                .andExpect(jsonPath("$.fieldErrors.expectedResult").exists());
        mvc.perform(json(put("/api/demos/7/results/4"), "{}")).andExpect(status().isBadRequest());
        mvc.perform(post("/api/demos/7/complete")).andExpect(status().isForbidden()); // no CSRF token
        verifyNoInteractions(service);
    }
}
