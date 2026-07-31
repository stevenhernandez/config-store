package com.feanor114.configstore.service;

import com.feanor114.configstore.model.ChangeEvent;
import com.feanor114.configstore.model.ChangeEvent.EntityKind;
import com.feanor114.configstore.model.ChangeEvent.EventType;
import com.feanor114.configstore.model.FeatureFlag;
import com.feanor114.configstore.storage.InMemoryStorageBackend;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FeatureFlagServiceTest {

    @Mock ChangeNotificationService notifications;
    @Captor ArgumentCaptor<ChangeEvent> eventCaptor;

    private FeatureFlagService service;

    @BeforeEach
    void setUp() {
        // Use real in-memory backend so we test the full flow without extra mocking
        service = new FeatureFlagService(new InMemoryStorageBackend(), notifications);
    }

    @Test
    void upsert_newFlag_publishesCreatedEvent() {
        service.upsert(new FeatureFlag("dark-mode", false, ""));

        verify(notifications).publish(eventCaptor.capture());
        ChangeEvent event = eventCaptor.getValue();
        assertThat(event.type()).isEqualTo(EventType.CREATED);
        assertThat(event.kind()).isEqualTo(EntityKind.FEATURE_FLAG);
        assertThat(event.key()).isEqualTo("dark-mode");
    }

    @Test
    void upsert_existingFlag_publishesUpdatedEvent() {
        service.upsert(new FeatureFlag("dark-mode", false, ""));
        clearInvocations(notifications);

        service.upsert(new FeatureFlag("dark-mode", true, ""));

        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.UPDATED);
    }

    @Test
    void upsert_returnsPersistedFlag() {
        FeatureFlag saved = service.upsert(new FeatureFlag("f", true, "desc"));
        assertThat(saved.getName()).isEqualTo("f");
        assertThat(saved.isEnabled()).isTrue();
    }

    @Test
    void get_existingFlag_returnsIt() {
        service.upsert(new FeatureFlag("f", true, ""));
        assertThat(service.get("f")).isPresent().hasValueSatisfying(f -> assertThat(f.getName()).isEqualTo("f"));
    }

    @Test
    void get_missingFlag_returnsEmpty() {
        assertThat(service.get("nope")).isEmpty();
    }

    @Test
    void listAll_returnsAllFlags() {
        service.upsert(new FeatureFlag("a", true, ""));
        service.upsert(new FeatureFlag("b", false, ""));
        assertThat(service.listAll()).hasSize(2);
    }

    @Test
    void setEnabled_existingFlag_togglesAndPublishes() {
        service.upsert(new FeatureFlag("f", false, ""));
        clearInvocations(notifications);

        Optional<FeatureFlag> result = service.setEnabled("f", true);

        assertThat(result).isPresent();
        assertThat(result.get().isEnabled()).isTrue();
        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.UPDATED);
    }

    @Test
    void setEnabled_missingFlag_returnsEmptyAndNoEvent() {
        Optional<FeatureFlag> result = service.setEnabled("ghost", true);
        assertThat(result).isEmpty();
        verifyNoInteractions(notifications);
    }

    @Test
    void delete_existingFlag_returnsTrueAndPublishesDeletedEvent() {
        service.upsert(new FeatureFlag("f", true, ""));
        clearInvocations(notifications);

        boolean deleted = service.delete("f");

        assertThat(deleted).isTrue();
        assertThat(service.get("f")).isEmpty();
        verify(notifications).publish(eventCaptor.capture());
        assertThat(eventCaptor.getValue().type()).isEqualTo(EventType.DELETED);
    }

    @Test
    void delete_missingFlag_returnsFalseAndNoEvent() {
        boolean deleted = service.delete("ghost");
        assertThat(deleted).isFalse();
        verifyNoInteractions(notifications);
    }
}
