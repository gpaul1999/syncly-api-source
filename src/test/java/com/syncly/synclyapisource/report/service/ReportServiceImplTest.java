package com.syncly.synclyapisource.report.service;

import com.syncly.synclyapisource.report.dto.*;
import com.syncly.synclyapisource.report.enums.ReportGroupBy;
import com.syncly.synclyapisource.report.repository.ReportRepository;
import com.syncly.synclyapisource.report.service.impl.ReportServiceImpl;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ReportServiceImplTest {

    @Mock private ReportRepository reportRepository;
    @Mock private ShopRepository   shopRepository;

    @InjectMocks private ReportServiceImpl reportService;

    private final UUID userId = UUID.randomUUID();
    private final UUID shopId = UUID.randomUUID();

    private final OffsetDateTime from = OffsetDateTime.now().minusDays(30);
    private final OffsetDateTime to   = OffsetDateTime.now();

    // ── getDashboard — no shops ───────────────────────────────────────────────

    @Test
    void getDashboard_withNoShops_returnsAllZeros() {
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.empty());

        StepVerifier.create(reportService.getDashboard(userId))
                .assertNext(d -> {
                    assertThat(d.getRevenueToday()).isEqualByComparingTo(BigDecimal.ZERO);
                    assertThat(d.getOrdersToday()).isZero();
                    assertThat(d.getLowStockCount()).isZero();
                })
                .verifyComplete();

        verifyNoInteractions(reportRepository);
    }

    // ── getDashboard — with shops ─────────────────────────────────────────────

    @Test
    void getDashboard_withShops_executesAllNineQueriesAndBuildsResponse() {
        Shop shop = shop(shopId, userId);
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.just(shop));
        when(reportRepository.getTotalRevenue(any(), any(), any()))
                .thenReturn(Mono.just(BigDecimal.valueOf(500000)));
        when(reportRepository.getOrderCount(any(), any(), any())).thenReturn(Mono.just(10L));
        when(reportRepository.getOrderCountByStatus(any(), any(), any()))
                .thenReturn(Mono.just(Map.of("DELIVERED", 8L, "CANCELLED", 2L)));
        when(reportRepository.getOrderCountByPlatform(any(), any(), any()))
                .thenReturn(Mono.just(Map.of("SHOPEE", 10L)));
        when(reportRepository.getInventoryCounts(userId))
                .thenReturn(Mono.just(new long[]{50L, 3L, 1L}));

        StepVerifier.create(reportService.getDashboard(userId))
                .assertNext(d -> {
                    assertThat(d.getRevenueToday()).isEqualByComparingTo(BigDecimal.valueOf(500000));
                    assertThat(d.getOrdersToday()).isEqualTo(10L);
                    assertThat(d.getLowStockCount()).isEqualTo(3L);
                    assertThat(d.getOutOfStockCount()).isEqualTo(1L);
                    assertThat(d.getOrdersByStatus()).containsKey("DELIVERED");
                    assertThat(d.getOrdersByPlatform()).containsKey("SHOPEE");
                })
                .verifyComplete();

        // getTotalRevenue called 3× (today, week, month), getOrderCount 3× (today, week, month)
        verify(reportRepository, times(3)).getTotalRevenue(any(), any(), any());
        verify(reportRepository, times(3)).getOrderCount(any(), any(), any());
    }

    // ── getRevenueReport — no shops ───────────────────────────────────────────

    @Test
    void getRevenueReport_withNoShops_returnsEmptyReport() {
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.empty());

        StepVerifier.create(reportService.getRevenueReport(userId, from, to, ReportGroupBy.DAY))
                .assertNext(r -> {
                    assertThat(r.getTotalRevenue()).isEqualByComparingTo(BigDecimal.ZERO);
                    assertThat(r.getTotalOrders()).isZero();
                    assertThat(r.getSeries()).isEmpty();
                })
                .verifyComplete();

        verifyNoInteractions(reportRepository);
    }

    // ── getRevenueReport — with shops ─────────────────────────────────────────

    @Test
    void getRevenueReport_withShops_delegatesToRepositoryWithCorrectGroupBy() {
        Shop shop = shop(shopId, userId);
        RevenueDataPoint point = RevenueDataPoint.builder()
                .period(from)
                .revenue(BigDecimal.valueOf(100000))
                .orderCount(2L)
                .build();

        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.just(shop));
        when(reportRepository.getRevenueSeries(any(), eq(from), eq(to), eq("week")))
                .thenReturn(Flux.just(point));
        when(reportRepository.getTotalRevenue(any(), eq(from), eq(to)))
                .thenReturn(Mono.just(BigDecimal.valueOf(100000)));
        when(reportRepository.getOrderCount(any(), eq(from), eq(to)))
                .thenReturn(Mono.just(2L));

        StepVerifier.create(reportService.getRevenueReport(userId, from, to, ReportGroupBy.WEEK))
                .assertNext(r -> {
                    assertThat(r.getTotalRevenue()).isEqualByComparingTo(BigDecimal.valueOf(100000));
                    assertThat(r.getTotalOrders()).isEqualTo(2L);
                    assertThat(r.getSeries()).hasSize(1);
                })
                .verifyComplete();

        verify(reportRepository).getRevenueSeries(any(), any(), any(), eq("week"));
    }

    // ── getOrderStats ─────────────────────────────────────────────────────────

    @Test
    void getOrderStats_withNoShops_returnsEmptyStats() {
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.empty());

        StepVerifier.create(reportService.getOrderStats(userId, from, to))
                .assertNext(s -> {
                    assertThat(s.getTotal()).isZero();
                    assertThat(s.getByStatus()).isEmpty();
                    assertThat(s.getByPlatform()).isEmpty();
                })
                .verifyComplete();
    }

    // ── getTopProducts ────────────────────────────────────────────────────────

    @Test
    void getTopProducts_withNoShops_returnsEmptyFlux() {
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.empty());

        StepVerifier.create(reportService.getTopProducts(userId, from, to, 10))
                .verifyComplete();

        verifyNoInteractions(reportRepository);
    }

    @Test
    void getTopProducts_withShops_delegatesToRepository() {
        Shop shop = shop(shopId, userId);
        TopProductItem item = TopProductItem.builder()
                .platformSku("SKU-001")
                .productName("T-Shirt")
                .totalQuantity(50L)
                .totalRevenue(BigDecimal.valueOf(5000000))
                .build();

        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.just(shop));
        when(reportRepository.getTopProducts(any(), eq(from), eq(to), eq(5)))
                .thenReturn(Flux.just(item));

        StepVerifier.create(reportService.getTopProducts(userId, from, to, 5))
                .assertNext(p -> assertThat(p.getProductName()).isEqualTo("T-Shirt"))
                .verifyComplete();
    }

    // ── getInventoryOverview ──────────────────────────────────────────────────

    @Test
    void getInventoryOverview_aggregatesCountsAndAlertItems() {
        InventoryItem alertItem = InventoryItem.builder()
                .productId(UUID.randomUUID())
                .productName("Low Item")
                .available(2)
                .lowStockThreshold(5)
                .stockStatus("LOW")
                .build();

        when(reportRepository.getInventoryCounts(userId))
                .thenReturn(Mono.just(new long[]{100L, 5L, 2L}));
        when(reportRepository.getInventoryAlertItems(eq(userId), anyInt()))
                .thenReturn(Flux.just(alertItem));

        StepVerifier.create(reportService.getInventoryOverview(userId, 50))
                .assertNext(r -> {
                    assertThat(r.getTotalProducts()).isEqualTo(100L);
                    assertThat(r.getLowStockCount()).isEqualTo(5L);
                    assertThat(r.getOutOfStockCount()).isEqualTo(2L);
                    assertThat(r.getAlertItems()).hasSize(1);
                    assertThat(r.getAlertItems().get(0).getProductName()).isEqualTo("Low Item");
                })
                .verifyComplete();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Shop shop(UUID id, UUID userId) {
        return Shop.builder()
                .id(id)
                .userId(userId)
                .platform("SHOPEE")
                .shopName("Test Shop")
                .status("ACTIVE")
                .build();
    }
}
