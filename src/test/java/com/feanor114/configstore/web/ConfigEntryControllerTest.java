package com.feanor114.configstore.web;

import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.ConfigEntry.ValueType;
import com.feanor114.configstore.service.ConfigEntryService;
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

@WebMvcTest(ConfigEntryController.class)
class ConfigEntryControllerTest {

    @Autowired MockMvc mvc;
    @MockitoBean  ConfigEntryService service;

    private static final ConfigEntry TIMEOUT =
            new ConfigEntry("payments.timeout-ms", "5000", ValueType.INTEGER, "HTTP timeout");

    @Test
    void listAll_returnsJsonArray() throws Exception {
        when(service.listAll()).thenReturn(List.of(TIMEOUT));

        mvc.perform(get("/api/config"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].key").value("payments.timeout-ms"))
                .andExpect(jsonPath("$[0].value").value("5000"));
    }

    @Test
    void getOne_existingEntry_returns200() throws Exception {
        when(service.get("payments.timeout-ms")).thenReturn(Optional.of(TIMEOUT));

        mvc.perform(get("/api/config/payments.timeout-ms"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valueType").value("INTEGER"));
    }

    @Test
    void getOne_missingEntry_returns404() throws Exception {
        when(service.get("ghost")).thenReturn(Optional.empty());

        mvc.perform(get("/api/config/ghost"))
                .andExpect(status().isNotFound());
    }

    @Test
    void upsert_newEntry_returns201() throws Exception {
        when(service.get("new.key")).thenReturn(Optional.empty());
        when(service.upsert(any())).thenReturn(
                new ConfigEntry("new.key", "hello", ValueType.STRING, ""));

        mvc.perform(put("/api/config/new.key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"hello\",\"valueType\":\"STRING\",\"description\":\"\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.key").value("new.key"));
    }

    @Test
    void upsert_existingEntry_returns200() throws Exception {
        when(service.get("payments.timeout-ms")).thenReturn(Optional.of(TIMEOUT));
        when(service.upsert(any())).thenReturn(TIMEOUT);

        mvc.perform(put("/api/config/payments.timeout-ms")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"5000\",\"valueType\":\"INTEGER\",\"description\":\"HTTP timeout\"}"))
                .andExpect(status().isOk());
    }

    @Test
    void patchValue_existingEntry_returns200() throws Exception {
        ConfigEntry updated = new ConfigEntry("payments.timeout-ms", "10000", ValueType.INTEGER, "");
        when(service.setValue("payments.timeout-ms", "10000")).thenReturn(Optional.of(updated));

        mvc.perform(patch("/api/config/payments.timeout-ms/value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"10000\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.value").value("10000"));
    }

    @Test
    void patchValue_missingEntry_returns404() throws Exception {
        when(service.setValue(eq("ghost"), anyString())).thenReturn(Optional.empty());

        mvc.perform(patch("/api/config/ghost/value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"x\"}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void patchValue_missingBody_returns400() throws Exception {
        mvc.perform(patch("/api/config/k/value")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void delete_existingEntry_returns204() throws Exception {
        when(service.delete("payments.timeout-ms")).thenReturn(true);

        mvc.perform(delete("/api/config/payments.timeout-ms"))
                .andExpect(status().isNoContent());
    }

    @Test
    void delete_missingEntry_returns404() throws Exception {
        when(service.delete("ghost")).thenReturn(false);

        mvc.perform(delete("/api/config/ghost"))
                .andExpect(status().isNotFound());
    }

    @Test
    void upsert_defaultsValueTypeToString_whenNotProvided() throws Exception {
        when(service.get("k")).thenReturn(Optional.empty());
        ConfigEntry saved = new ConfigEntry("k", "v", ValueType.STRING, "");
        when(service.upsert(any())).thenReturn(saved);

        mvc.perform(put("/api/config/k")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"value\":\"v\"}"))
                .andExpect(status().isCreated());
    }
}
