package com.feanor114.configstore.service;

import com.feanor114.configstore.model.ChangeEvent;
import com.feanor114.configstore.model.ChangeEvent.EntityKind;
import com.feanor114.configstore.model.ChangeEvent.EventType;
import com.feanor114.configstore.model.ConfigEntry;
import com.feanor114.configstore.model.ConfigEntry.ValueType;
import com.feanor114.configstore.storage.InMemoryStorageBackend;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ConfigEntryServiceTest {

    @Mock ChangeNotificationService notifications;
    @Captor ArgumentCaptor<ChangeEvent> eventCaptor;

    private ConfigEntryService service;

    @BeforeEach
    void setUp() {
        service = new ConfigEntryService(new InMemoryStorageBackend(), notifications);
    }

    @Test
    void upsert_newEntry_publishesCreatedEvent() {
        service.upsert(new ConfigEntry("k", "v", ValueType.STRING, ""));

        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.CREATED);
        assertThat(eventCaptor.getValue().kind()).isEqualTo(EntityKind.CONFIG_ENTRY);
        assertThat(eventCaptor.getValue().key()).isEqualTo("k");
    }

    @Test
    void upsert_existingEntry_publishesUpdatedEvent() {
        service.upsert(new ConfigEntry("k", "v1", ValueType.STRING, ""));
        clearInvocations(notifications);

        service.upsert(new ConfigEntry("k", "v2", ValueType.STRING, ""));

        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.UPDATED);
    }

    @Test
    void get_existingEntry_returnsIt() {
        service.upsert(new ConfigEntry("timeout", "5000", ValueType.INTEGER, ""));
        assertThat(service.get("timeout")).isPresent()
                .hasValueSatisfying(e -> assertThat(e.asInt()).isEqualTo(5000));
    }

    @Test
    void get_missingKey_returnsEmpty() {
        assertThat(service.get("ghost")).isEmpty();
    }

    @Test
    void listAll_returnsAllEntries() {
        service.upsert(new ConfigEntry("k1", "v1", ValueType.STRING,  ""));
        service.upsert(new ConfigEntry("k2", "v2", ValueType.STRING,  ""));
        assertThat(service.listAll()).hasSize(2);
    }

    @Test
    void setValue_existingKey_updatesValueAndPublishes() {
        service.upsert(new ConfigEntry("timeout", "1000", ValueType.INTEGER, ""));
        clearInvocations(notifications);

        var result = service.setValue("timeout", "2000");

        assertThat(result).isPresent();
        assertThat(result.get().getValue()).isEqualTo("2000");
        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.UPDATED);
    }

    @Test
    void setValue_missingKey_returnsEmptyAndNoEvent() {
        var result = service.setValue("ghost", "v");
        assertThat(result).isEmpty();
        verifyNoInteractions(notifications);
    }

    @Test
    void setValue_preservesTypeAndDescription() {
        service.upsert(new ConfigEntry("k", "42", ValueType.INTEGER, "my description"));
        clearInvocations(notifications);

        var result = service.setValue("k", "99");

        assertThat(result).isPresent().hasValueSatisfying(e -> {
            assertThat(e.getValueType()).isEqualTo(ValueType.INTEGER);
            assertThat(e.getDescription()).isEqualTo("my description");
            assertThat(e.asInt()).isEqualTo(99);
        });
    }

    @Test
    void delete_existingKey_returnsTrueAndPublishesDeletedEvent() {
        service.upsert(new ConfigEntry("k", "v", ValueType.STRING, ""));
        clearInvocations(notifications);

        boolean deleted = service.delete("k");

        assertThat(deleted).isTrue();
        assertThat(service.get("k")).isEmpty();
        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.DELETED);
    }

    @Test
    void delete_missingKey_returnsFalseAndNoEvent() {
        boolean deleted = service.delete("ghost");
        assertThat(deleted).isFalse();
        verifyNoInteractions(notifications);
    }
}
