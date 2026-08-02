package com.feanor114.configstore.web;

import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.service.FeatureFlagService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(FeatureFlagController.class)
class FeatureFlagControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean  FeatureFlagService service;

    private static final FeatureFlag DARK_MODE =
            new FeatureFlag("dark-mode", true, "Enable dark UI");

    @Test
    void listAll_returnsJsonArray() throws Exception {
        when(service.listAll()).thenReturn(List.of(DARK_MODE));

        mvc.perform(get("/api/flags"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("dark-mode"))
                .andExpect(jsonPath("$[0].enabled").value(true));
    }

    @Test
    void getOne_existingFlag_returns200() throws Exception {
        when(service.get("dark-mode")).thenReturn(Optional.of(DARK_MODE));

        mvc.perform(get("/api/flags/dark-mode"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("dark-mode"));
    }

    @Test
    void getOne_missingFlag_returns404() throws Exception {
        when(service.get("ghost")).thenReturn(Optional.empty());

        mvc.perform(get("/api/flags/ghost"))
                .andExpect(status().isNotFound());
    }

    @Test
    void upsert_newFlag_returns201() throws Exception {
        when(service.get("new-flag")).thenReturn(Optional.empty());
        when(service.upsert(any())).thenReturn(new FeatureFlag("new-flag", false, ""));

        mvc.perform(put("/api/flags/new-flag")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false,\"description\":\"\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("new-flag"));
    }

    @Test
    void upsert_existingFlag_returns200() throws Exception {
        when(service.get("dark-mode")).thenReturn(Optional.of(DARK_MODE));
        when(service.upsert(any())).thenReturn(DARK_MODE);

        mvc.perform(put("/api/flags/dark-mode")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true,\"description\":\"Enable dark UI\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void patchEnabled_existingFlag_returns200() throws Exception {
        FeatureFlag updated = new FeatureFlag("dark-mode", false, "");
        when(service.setEnabled("dark-mode", false)).thenReturn(Optional.of(updated));

        mvc.perform(patch("/api/flags/dark-mode/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":false}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.enabled").value(false));
    }

    @Test
    void patchEnabled_missingFlag_returns404() throws Exception {
        when(service.setEnabled(eq("ghost"), anyBoolean())).thenReturn(Optional.empty());

        mvc.perform(patch("/api/flags/ghost/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"enabled\":true}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchEnabled_missingBody_returns400() throws Exception {
        mvc.perform(patch("/api/flags/dark-mode/enabled")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void delete_existingFlag_returns204() throws Exception {
        when(service.delete("dark-mode")).thenReturn(true);

        mvc.perform(delete("/api/flags/dark-mode"))
                .andExpect(status().isNoContent());
    }

    @Test
    void delete_missingFlag_returns404() throws Exception {
        when(service.delete("ghost")).thenReturn(false);

        mvc.perform(delete("/api/flags/ghost"))
                .andExpect(status().isNotFound());
    }
}
