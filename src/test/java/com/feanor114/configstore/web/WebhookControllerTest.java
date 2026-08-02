package com.feanor114.configstore.web;

import com.feanor114.configstore.service.ChangeNotificationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Set;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(WebhookController.class)
class WebhookControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean  ChangeNotificationService notifications;

    @Test
    void listWebhooks_returnsRegisteredUrls() throws Exception {
        when(notifications.listWebhooks()).thenReturn(Set.of("http://example.com/hook"));

        mvc.perform(get("/api/webhooks"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0]").value("http://example.com/hook"));
    }

    @Test
    void register_newUrl_returns201() throws Exception {
        when(notifications.registerWebhook("http://svc.internal/hook")).thenReturn(true);

        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://svc.internal/hook\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("registered"));
    }

    @Test
    void register_alreadyExistingUrl_returns200WithAlreadyRegistered() throws Exception {
        when(notifications.registerWebhook("http://svc.internal/hook")).thenReturn(false);

        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://svc.internal/hook\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("already_registered"));
    }

    @Test
    void register_blankUrl_returns400() throws Exception {
        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void register_missingUrl_returns400() throws Exception {
        mvc.perform(post("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void remove_existingUrl_returns204() throws Exception {
        when(notifications.removeWebhook("http://svc.internal/hook")).thenReturn(true);

        mvc.perform(delete("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://svc.internal/hook\"}"))
                .andExpect(status().isNoContent());
    }

    @Test
    void remove_missingUrl_returns404() throws Exception {
        when(notifications.removeWebhook("http://gone.example.com/hook")).thenReturn(false);

        mvc.perform(delete("/api/webhooks")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"url\":\"http://gone.example.com/hook\"}"))
                .andExpect(status().isNotFound());
    }
}
