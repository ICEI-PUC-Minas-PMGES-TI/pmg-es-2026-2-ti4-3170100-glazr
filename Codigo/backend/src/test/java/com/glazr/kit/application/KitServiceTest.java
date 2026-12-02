package com.glazr.kit.application;

import com.glazr.kit.api.KitComponentRequest;
import com.glazr.kit.api.KitRequest;
import com.glazr.kit.api.KitResponse;
import com.glazr.kit.infrastructure.KitComponentEntity;
import com.glazr.kit.infrastructure.KitEntity;
import com.glazr.kit.infrastructure.KitRepository;
import com.glazr.shared.exception.ConflictException;
import com.glazr.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class KitServiceTest {

    private static KitRequest request(String name) {
        return new KitRequest(name, "Incolor", new BigDecimal("1250.00"),
                List.of(new KitComponentRequest(name, 2, null)));
    }

    @Test
    void rejectsDuplicateKitNameWithStableConflictCode() {
        KitRepository kits = mock(KitRepository.class);
        when(kits.findByNameIgnoreCase("Kit Box")).thenReturn(Optional.of(KitEntity.create(
                "Kit Box", "Incolor", BigDecimal.ONE,
                List.of(KitComponentEntity.create("Vidro", 1, null)), Clock.systemUTC().instant())));
        KitService service = new KitService(kits, Clock.systemUTC());

        assertThatThrownBy(() -> service.create(request("Kit Box")))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("DUPLICATE_KIT");
    }

    @Test
    void createBuildsKitWithComponentsAndPersistsIt() {
        KitRepository kits = mock(KitRepository.class);
        when(kits.findByNameIgnoreCase("Kit Box")).thenReturn(Optional.empty());
        when(kits.saveAndFlush(org.mockito.ArgumentMatchers.any(KitEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        KitService service = new KitService(kits, Clock.systemUTC());

        KitResponse response = service.create(request("Kit Box"));

        assertThat(response.name()).isEqualTo("Kit Box");
        assertThat(response.components()).extracting(KitResponse.Component::name).containsExactly("Kit Box");
        ArgumentCaptor<KitEntity> captor = ArgumentCaptor.forClass(KitEntity.class);
        verify(kits).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getComponents()).hasSize(1);
    }

    @Test
    void replaceUpdatesKitAndReplacesAllComponentsBeforePersisting() {
        KitRepository kits = mock(KitRepository.class);
        Instant createdAt = Instant.parse("2026-01-01T10:00:00Z");
        Instant updatedAt = Instant.parse("2026-01-02T12:00:00Z");
        KitComponentEntity oldComponent = KitComponentEntity.create("Componente antigo", 1, null);
        KitEntity existing = KitEntity.create("Kit antigo", "Incolor", BigDecimal.ONE,
                List.of(oldComponent), createdAt);
        when(kits.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(kits.findByNameIgnoreCase("Kit novo")).thenReturn(Optional.empty());
        when(kits.saveAndFlush(org.mockito.ArgumentMatchers.any(KitEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        KitService service = new KitService(kits, Clock.fixed(updatedAt, ZoneOffset.UTC));
        KitRequest replacement = new KitRequest("Kit novo", "Preto", new BigDecimal("250.00"),
                List.of(new KitComponentRequest("Vidro", 2, "Temperado"),
                        new KitComponentRequest("Dobradiça", 4, null)));

        KitResponse response = service.replace(existing.getId(), replacement);

        assertThat(response.id()).isEqualTo(existing.getId());
        assertThat(response.name()).isEqualTo("Kit novo");
        assertThat(response.color()).isEqualTo("Preto");
        assertThat(response.price()).isEqualByComparingTo("250.00");
        assertThat(response.createdAt()).isEqualTo(createdAt);
        assertThat(response.updatedAt()).isEqualTo(updatedAt);
        assertThat(response.components())
                .extracting(KitResponse.Component::name, KitResponse.Component::quantity, KitResponse.Component::notes)
                .containsExactlyInAnyOrder(tuple("Vidro", 2, "Temperado"), tuple("Dobradiça", 4, null));
        ArgumentCaptor<KitEntity> captor = ArgumentCaptor.forClass(KitEntity.class);
        verify(kits).saveAndFlush(captor.capture());
        assertThat(captor.getValue()).isSameAs(existing);
        assertThat(captor.getValue().getComponents()).doesNotContain(oldComponent)
                .extracting(KitComponentEntity::getName, KitComponentEntity::getQuantity, KitComponentEntity::getNotes)
                .containsExactlyInAnyOrder(tuple("Vidro", 2, "Temperado"), tuple("Dobradiça", 4, null));
    }

    @Test
    void replaceAllowsKeepingTheCurrentKitName() {
        KitRepository kits = mock(KitRepository.class);
        KitEntity existing = KitEntity.create("Kit Box", "Incolor", BigDecimal.ONE,
                List.of(KitComponentEntity.create("Vidro", 1, null)), Clock.systemUTC().instant());
        when(kits.findById(existing.getId())).thenReturn(Optional.of(existing));
        when(kits.findByNameIgnoreCase("Kit Box")).thenReturn(Optional.of(existing));
        when(kits.saveAndFlush(org.mockito.ArgumentMatchers.any(KitEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        KitService service = new KitService(kits, Clock.systemUTC());

        KitResponse response = service.replace(existing.getId(), request("Kit Box"));

        assertThat(response.name()).isEqualTo("Kit Box");
        assertThat(response.price()).isEqualByComparingTo("1250.00");
        verify(kits).saveAndFlush(existing);
    }

    @Test
    void replaceFailsWhenKitDoesNotExist() {
        KitRepository kits = mock(KitRepository.class);
        UUID unknownId = UUID.fromString("00000000-0000-0000-0000-000000000009");
        when(kits.findById(unknownId)).thenReturn(Optional.empty());
        KitService service = new KitService(kits, Clock.systemUTC());

        assertThatThrownBy(() -> service.replace(unknownId, request("Kit")))
                .isInstanceOf(ResourceNotFoundException.class)
                .extracting("code")
                .isEqualTo("RESOURCE_NOT_FOUND");
    }
}
