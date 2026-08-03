package com.feanor114.configstore.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.feanor114.configstore.model.ChangeEvent;
import com.feanor114.configstore.model.ChangeEvent.EntityKind;
import com.feanor114.configstore.model.ChangeEvent.EventType;
import com.feanor114.configstore.model.ConfigEntry;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.*;

class ChangeNotificationServiceTest {

    private final ObjectMapper mapper = new ObjectMapper();

    private ChangeNotificationService service() {
        return new ChangeNotificationService(new WebhookUrlPolicy(List.of()));
    }

    /**
     * Captures what actually reaches an SSE subscriber. Deliveries go out through
     * SseEmitter, so asserting on the emitter is the only way to see the serialized
     * body without reaching into private state.
     */
    private List<String> captureSse(ChangeEvent event) {
        List<String> sent = new ArrayList<>();
        SseEmitter recording = new SseEmitter(Long.MAX_VALUE) {
            @Override
            public void send(SseEventBuilder builder) {
                // build() yields the wire form in parts: the "data:" prefix, the
                // payload, then the blank-line terminator. Only the payload is under
                // test, so drop the framing.
                builder.build().stream()
                        .map(part -> String.valueOf(part.getData()))
                        .filter(s -> s.trim().startsWith("{"))
                        .forEach(sent::add);
            }
        };

        ChangeNotificationService svc = service();
        // subscribe() hands back an emitter it built itself, which gives the test no
        // way to observe the bytes. Swap in a recording one instead.
        registerEmitter(svc, recording);
        svc.publish(event);
        return sent;
    }

    private void registerEmitter(ChangeNotificationService svc, SseEmitter emitter) {
        try {
            var field = ChangeNotificationService.class.getDeclaredField("emitters");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            List<SseEmitter> emitters = (List<SseEmitter>) field.get(svc);
            emitters.add(emitter);
        } catch (ReflectiveOperationException e) {
            throw new AssertionError(e);
        }
    }

    @Test
    void deletionEvent_carriesTypeKindAndKey() throws Exception {
        // Regression: deletions publish a null payload. Map.of throws NPE on null
        // values, and the catch turned every deletion into a bare "{}" — subscribers
        // were told something changed but never what.
        ChangeEvent deletion = ChangeEvent.of(
                EventType.DELETED, EntityKind.CONFIG_ENTRY, "payments.timeout-ms", null);

        List<String> sent = captureSse(deletion);

        assertThat(sent).hasSize(1);
        JsonNode json = mapper.readTree(sent.get(0));
        assertThat(json.get("type").asText()).isEqualTo("DELETED");
        assertThat(json.get("kind").asText()).isEqualTo("CONFIG_ENTRY");
        assertThat(json.get("key").asText()).isEqualTo("payments.timeout-ms");
        assertThat(json.get("payload").isNull()).isTrue();
        assertThat(json.get("occurredAt").asText()).isNotBlank();
    }

    @Test
    void updateEvent_carriesTheEntityPayload() throws Exception {
        ConfigEntry entry = new ConfigEntry(
                "payments.timeout-ms", "3000", ConfigEntry.ValueType.INTEGER, "Gateway timeout");
        ChangeEvent update = ChangeEvent.of(
                EventType.UPDATED, EntityKind.CONFIG_ENTRY, entry.getKey(), entry);

        JsonNode json = mapper.readTree(captureSse(update).get(0));

        assertThat(json.get("type").asText()).isEqualTo("UPDATED");
        assertThat(json.get("payload").get("value").asText()).isEqualTo("3000");
    }

    @Test
    void registeringADeniedUrlThrowsAndStoresNothing() {
        ChangeNotificationService svc = service();

        assertThatThrownBy(() -> svc.registerWebhook("http://169.254.169.254/latest/meta-data/"))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(svc.listWebhooks()).isEmpty();
    }
}
