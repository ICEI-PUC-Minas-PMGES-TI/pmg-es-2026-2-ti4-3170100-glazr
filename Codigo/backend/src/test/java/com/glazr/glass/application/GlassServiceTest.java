package com.glazr.glass.application;

import com.glazr.glass.api.CreateGlassRequest;
import com.glazr.glass.api.GlassResponse;
import com.glazr.glass.api.UpdateGlassRequest;
import com.glazr.glass.infrastructure.GlassEntity;
import com.glazr.glass.infrastructure.GlassRepository;
import com.glazr.inventory.infrastructure.GlassSheetRepository;
import com.glazr.shared.exception.ConflictException;
import com.glazr.shared.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GlassServiceTest {

    private final GlassRepository glasses = mock(GlassRepository.class);
    private final GlassSheetRepository sheets = mock(GlassSheetRepository.class);
    private final GlassService service = new GlassService(glasses, sheets, Clock.systemUTC());

    @ParameterizedTest
    @MethodSource("searchFilters")
    void normalizesTextFiltersWithoutChangingOtherSearchOptions(
            String query, String finish, String expectedQuery, String expectedFinish) {
        BigDecimal thickness = new BigDecimal("8.00");
        Pageable pageable = PageRequest.of(1, 10, Sort.by("name"));
        when(glasses.search(expectedQuery, thickness, expectedFinish, false, pageable))
                .thenReturn(Page.empty(pageable));

        Page<GlassResponse> result = service.list(query, thickness, finish, false, pageable);

        verify(glasses).search(expectedQuery, thickness, expectedFinish, false, pageable);
        assertThat(result.getContent()).isEmpty();
        assertThat(result.getPageable()).isEqualTo(pageable);
    }

    private static Stream<Arguments> searchFilters() {
        return Stream.of(
                Arguments.of(null, null, null, null),
                Arguments.of("", "", null, null),
                Arguments.of(" \t\n", "\u2003", null, null),
                Arguments.of("  Vidro Temperado  ", "\tLapidado\n", "Vidro Temperado", "Lapidado"),
                Arguments.of(null, " Fosco ", null, "Fosco"),
                Arguments.of(" Vidro  Temperado ", null, "Vidro  Temperado", null),
                Arguments.of("\u2003Vidro\u2003", "Lapidado", "Vidro", "Lapidado")
        );
    }

    @Test
    void listsWithoutOptionalFiltersAndPreservesResponseAndPagination() {
        GlassEntity glass = GlassEntity.create(
                "Vidro Temperado", new BigDecimal("8.00"), "Lapidado", "Incolor",
                new BigDecimal("150.00"), Clock.systemUTC().instant());
        Pageable pageable = PageRequest.of(2, 5, Sort.by("name"));
        when(glasses.search(null, null, null, null, pageable))
                .thenReturn(new PageImpl<>(List.of(glass), pageable, 16));

        Page<GlassResponse> result = service.list(null, null, null, null, pageable);

        verify(glasses).search(null, null, null, null, pageable);
        assertThat(result.getContent()).containsExactly(new GlassResponse(
                glass.getId(), "Vidro Temperado", new BigDecimal("8.00"), "Lapidado", "Incolor",
                new BigDecimal("150.00"), true, glass.getCreatedAt(), glass.getUpdatedAt()));
        assertThat(result.getPageable()).isEqualTo(pageable);
        assertThat(result.getTotalElements()).isEqualTo(16);
        assertThat(result.getTotalPages()).isEqualTo(4);
    }

    @Test
    void rejectsDuplicateCompositeAttributes() {
        GlassEntity existing = GlassEntity.create(
                "Vidro Temperado",
                new BigDecimal("8.00"),
                "Lapidado",
                "Incolor",
                new BigDecimal("150.00"),
                Clock.systemUTC().instant()
        );

        when(glasses.findByNameIgnoreCaseAndThicknessMmAndFinishIgnoreCaseAndColorIgnoreCase(
                "Vidro Temperado", new BigDecimal("8.00"), "Lapidado", "Incolor"
        )).thenReturn(Optional.of(existing));

        CreateGlassRequest request = new CreateGlassRequest(
                "Vidro Temperado",
                new BigDecimal("8.00"),
                "Lapidado",
                "Incolor",
                new BigDecimal("160.00")
        );

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("DUPLICATE_GLASS");
    }

    @Test
    void createsAndPersistsNewGlass() {
        when(glasses.findByNameIgnoreCaseAndThicknessMmAndFinishIgnoreCaseAndColorIgnoreCase(
                any(), any(), any(), any()
        )).thenReturn(Optional.empty());

        when(glasses.saveAndFlush(any(GlassEntity.class))).thenAnswer(i -> i.getArgument(0));

        CreateGlassRequest request = new CreateGlassRequest(
                "Vidro Temperado",
                new BigDecimal("8.00"),
                "Lapidado",
                "Incolor",
                new BigDecimal("150.00")
        );

        GlassResponse response = service.create(request);
        assertThat(response.name()).isEqualTo("Vidro Temperado");
        assertThat(response.thicknessMm()).isEqualByComparingTo("8.00");
        assertThat(response.active()).isTrue();

        ArgumentCaptor<GlassEntity> captor = ArgumentCaptor.forClass(GlassEntity.class);
        verify(glasses).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("Vidro Temperado");
    }

    @Test
    void updateFailsWhenNotFound() {
        UUID unknownId = UUID.randomUUID();
        when(glasses.findById(unknownId)).thenReturn(Optional.empty());

        UpdateGlassRequest request = new UpdateGlassRequest(
                "Vidro",
                new BigDecimal("6.00"),
                "Lapidado",
                "Incolor",
                new BigDecimal("100.00")
        );

        assertThatThrownBy(() -> service.update(unknownId, request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void preventsDeletingGlassWithStockHistory() {
        GlassEntity glass = GlassEntity.create(
                "Vidro Temperado", new BigDecimal("8.00"), "Lapidado", "Incolor",
                new BigDecimal("150.00"), Clock.systemUTC().instant());
        when(glasses.findById(glass.getId())).thenReturn(Optional.of(glass));
        when(sheets.existsByGlassId(glass.getId())).thenReturn(true);

        assertThatThrownBy(() -> service.delete(glass.getId()))
                .isInstanceOf(ConflictException.class)
                .extracting("code")
                .isEqualTo("GLASS_HAS_STOCK_HISTORY");

        verify(glasses, never()).delete(any(GlassEntity.class));
    }
}
