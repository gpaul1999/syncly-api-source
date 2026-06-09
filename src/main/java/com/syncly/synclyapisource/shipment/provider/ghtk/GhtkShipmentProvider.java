package com.syncly.synclyapisource.shipment.provider.ghtk;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.shipment.config.ShipmentProperties;
import com.syncly.synclyapisource.shipment.dto.ShipmentCreationResult;
import com.syncly.synclyapisource.shipment.dto.ShipmentOrder;
import com.syncly.synclyapisource.shipment.dto.TrackingResponse;
import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import com.syncly.synclyapisource.shipment.provider.ShipmentProvider;
import com.syncly.synclyapisource.shipment.provider.ghtk.dto.GhtkApiResponse;
import com.syncly.synclyapisource.shipment.provider.ghtk.dto.GhtkCreateOrderRequest;
import com.syncly.synclyapisource.shipment.provider.ghtk.dto.GhtkTrackingResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Component
@Slf4j
public class GhtkShipmentProvider implements ShipmentProvider {

    private final WebClient webClient;
    private final ShipmentProperties properties;

    public GhtkShipmentProvider(ShipmentProperties properties) {
        this.webClient = WebClient.builder().build();
        this.properties = properties;
    }

    @Override
    public ShipmentCarrier getCarrier() {
        return ShipmentCarrier.GHTK;
    }

    @Override
    public Mono<ShipmentCreationResult> createShipment(ShipmentOrder order) {
        ShipmentProperties.Ghtk cfg = properties.getGhtk();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHTK credentials not configured"));
        }

        List<GhtkCreateOrderRequest.GhtkProduct> products = order.getItems() == null ? List.of() :
                order.getItems().stream()
                        .map(i -> GhtkCreateOrderRequest.GhtkProduct.builder()
                                .name(i.getName())
                                .weight(i.getWeight() / 1000.0)    // grams → kg
                                .quantity(i.getQuantity())
                                .productCode(i.getSku())
                                .build())
                        .collect(Collectors.toList());

        int codAmount = order.getCodAmount() != null ? order.getCodAmount().intValue() : 0;

        GhtkCreateOrderRequest req = GhtkCreateOrderRequest.builder()
                .order(GhtkCreateOrderRequest.GhtkOrder.builder()
                        .id(order.getPlatformOrderId())
                        .pickName(cfg.getPickName())
                        .pickAddress(cfg.getPickAddress())
                        .pickProvince(cfg.getPickProvince())
                        .pickDistrict(cfg.getPickDistrict())
                        .pickTel(cfg.getPickPhone())
                        .name(order.getRecipientName() != null ? order.getRecipientName() : "")
                        .address(order.getRecipientAddress() != null ? order.getRecipientAddress() : "")
                        .province(order.getRecipientProvince() != null ? order.getRecipientProvince() : "")
                        .district(order.getRecipientDistrict() != null ? order.getRecipientDistrict() : "")
                        .ward(order.getRecipientWard() != null ? order.getRecipientWard() : "")
                        .tel(order.getRecipientPhone() != null ? order.getRecipientPhone() : "")
                        .note(order.getNote())
                        .value(0)
                        .pickMoney(codAmount)
                        .weight(order.getWeight())
                        .isFreeship(codAmount == 0 ? 1 : 0)
                        .transport("road")
                        .build())
                .products(products)
                .build();

        return webClient.post()
                .uri(cfg.getBaseUrl() + "/services/shipment/order/?ver=1.5")
                .header("Token", cfg.getToken())
                .bodyValue(req)
                .retrieve()
                .bodyToMono(GhtkApiResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getOrder() == null) {
                        log.error("GHTK create order failed: {}", resp.getMessage());
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHTK: " + resp.getMessage()));
                    }
                    GhtkApiResponse.GhtkOrderData data = resp.getOrder();
                    OffsetDateTime estimated = parseGhtkDate(data.getEstimatedDeliverTime());
                    return Mono.just(ShipmentCreationResult.builder()
                            .trackingCode(data.getLabel())
                            .fee(BigDecimal.valueOf(data.getFee()))
                            .estimatedDelivery(estimated)
                            .build());
                });
    }

    @Override
    public Mono<TrackingResponse> getTracking(String trackingCode) {
        ShipmentProperties.Ghtk cfg = properties.getGhtk();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHTK credentials not configured"));
        }

        return webClient.get()
                .uri(cfg.getBaseUrl() + "/services/shipment/v2/" + trackingCode)
                .header("Token", cfg.getToken())
                .retrieve()
                .bodyToMono(GhtkTrackingResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getOrder() == null) {
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHTK tracking: " + resp.getMessage()));
                    }
                    GhtkTrackingResponse.GhtkOrderInfo info = resp.getOrder();
                    List<TrackingResponse.TrackingEvent> events = info.getListPickWorkFlows() == null
                            ? List.of()
                            : info.getListPickWorkFlows().stream()
                                    .map(w -> TrackingResponse.TrackingEvent.builder()
                                            .status(w.getStatusId())
                                            .description(w.getName())
                                            .location(w.getPartnerName())
                                            .timestamp(parseGhtkDate(w.getTime()))
                                            .build())
                                    .collect(Collectors.toList());
                    return Mono.just(TrackingResponse.builder()
                            .trackingCode(trackingCode)
                            .currentStatus(info.getStatus())
                            .events(events)
                            .build());
                });
    }

    @Override
    public Mono<String> getLabelUrl(String trackingCode) {
        // GHTK: label is available at a direct print URL
        ShipmentProperties.Ghtk cfg = properties.getGhtk();
        String url = cfg.getBaseUrl() + "/services/label/print?ids[]=" + trackingCode
                + "&token=" + cfg.getToken();
        return Mono.just(url);
    }

    @Override
    public Mono<Void> cancelShipment(String trackingCode) {
        ShipmentProperties.Ghtk cfg = properties.getGhtk();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHTK credentials not configured"));
        }

        return webClient.post()
                .uri(cfg.getBaseUrl() + "/services/shipment/cancel/" + trackingCode)
                .header("Token", cfg.getToken())
                .bodyValue(Map.of())
                .retrieve()
                .bodyToMono(GhtkApiResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess()) {
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHTK cancel: " + resp.getMessage()));
                    }
                    return Mono.<Void>empty();
                });
    }

    private OffsetDateTime parseGhtkDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return null;
        try {
            return OffsetDateTime.parse(dateStr, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (Exception e) {
            try {
                // GHTK sometimes returns "YYYY-MM-DD HH:mm:ss" format
                return OffsetDateTime.parse(dateStr.replace(" ", "T") + "+07:00",
                        DateTimeFormatter.ISO_OFFSET_DATE_TIME);
            } catch (Exception e2) {
                log.debug("Could not parse GHTK date '{}': {}", dateStr, e2.getMessage());
                return null;
            }
        }
    }
}
