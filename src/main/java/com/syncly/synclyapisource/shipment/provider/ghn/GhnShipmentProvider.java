package com.syncly.synclyapisource.shipment.provider.ghn;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.shipment.config.ShipmentProperties;
import com.syncly.synclyapisource.shipment.dto.ShipmentCreationResult;
import com.syncly.synclyapisource.shipment.dto.ShipmentOrder;
import com.syncly.synclyapisource.shipment.dto.TrackingResponse;
import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import com.syncly.synclyapisource.shipment.provider.ShipmentProvider;
import com.syncly.synclyapisource.shipment.provider.ghn.dto.GhnApiResponse;
import com.syncly.synclyapisource.shipment.provider.ghn.dto.GhnCreateOrderRequest;
import com.syncly.synclyapisource.shipment.provider.ghn.dto.GhnGenTokenData;
import com.syncly.synclyapisource.shipment.provider.ghn.dto.GhnOrderData;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.ParameterizedTypeReference;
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
public class GhnShipmentProvider implements ShipmentProvider {

    private final WebClient webClient;
    private final ShipmentProperties properties;

    public GhnShipmentProvider(ShipmentProperties properties) {
        this.webClient = WebClient.builder().build();
        this.properties = properties;
    }

    @Override
    public ShipmentCarrier getCarrier() {
        return ShipmentCarrier.GHN;
    }

    @Override
    public Mono<ShipmentCreationResult> createShipment(ShipmentOrder order) {
        ShipmentProperties.Ghn cfg = properties.getGhn();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHN credentials not configured"));
        }

        List<GhnCreateOrderRequest.Item> items = order.getItems() == null ? List.of() :
                order.getItems().stream()
                        .map(i -> GhnCreateOrderRequest.Item.builder()
                                .name(i.getName())
                                .quantity(i.getQuantity())
                                .weight(i.getWeight())
                                .build())
                        .collect(Collectors.toList());

        GhnCreateOrderRequest req = GhnCreateOrderRequest.builder()
                .toName(order.getRecipientName() != null ? order.getRecipientName() : "")
                .toPhone(order.getRecipientPhone() != null ? order.getRecipientPhone() : "")
                .toAddress(order.getRecipientAddress() != null ? order.getRecipientAddress() : "")
                .toWardName(order.getRecipientWard() != null ? order.getRecipientWard() : "")
                .toDistrictName(order.getRecipientDistrict() != null ? order.getRecipientDistrict() : "")
                .toProvinceName(order.getRecipientProvince() != null ? order.getRecipientProvince() : "")
                .codAmount(order.getCodAmount() != null ? order.getCodAmount().intValue() : 0)
                .weight(order.getWeight())
                .length(order.getLength())
                .width(order.getWidth())
                .height(order.getHeight())
                .serviceTypeId(carrierOption(order, "ghnServiceTypeId", 2))
                .paymentTypeId(carrierOption(order, "ghnPaymentTypeId", 1))
                .note(order.getNote())
                .items(items)
                .build();

        return webClient.post()
                .uri(cfg.getBaseUrl() + "/v2/shipping-order/create")
                .header("Token", cfg.getToken())
                .header("ShopId", cfg.getShopId())
                .bodyValue(req)
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<GhnApiResponse<GhnOrderData>>() {})
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getData() == null) {
                        log.error("GHN create order failed: {} - {}", resp.getCode(), resp.getMessage());
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHN: " + resp.getMessage()));
                    }
                    GhnOrderData data = resp.getData();
                    OffsetDateTime estimated = parseGhnDate(data.getExpectedDeliveryTime());
                    return Mono.just(ShipmentCreationResult.builder()
                            .trackingCode(data.getOrderCode())
                            .fee(BigDecimal.valueOf(data.getTotalFee()))
                            .estimatedDelivery(estimated)
                            .build());
                });
    }

    @Override
    public Mono<TrackingResponse> getTracking(String trackingCode) {
        ShipmentProperties.Ghn cfg = properties.getGhn();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHN credentials not configured"));
        }

        return webClient.post()
                .uri(cfg.getBaseUrl() + "/v2/shipping-order/detail")
                .header("Token", cfg.getToken())
                .header("ShopId", cfg.getShopId())
                .bodyValue(Map.of("order_codes", List.of(trackingCode)))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<GhnApiResponse<List<GhnOrderData>>>() {})
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getData() == null || resp.getData().isEmpty()) {
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHN: " + resp.getMessage()));
                    }
                    GhnOrderData detail = resp.getData().get(0);
                    List<TrackingResponse.TrackingEvent> events = detail.getLog() == null ? List.of() :
                            detail.getLog().stream()
                                    .map(l -> TrackingResponse.TrackingEvent.builder()
                                            .status(l.getStatus())
                                            .description(l.getStatus())
                                            .location(l.getLocation())
                                            .timestamp(parseGhnDate(l.getUpdatedDate()))
                                            .build())
                                    .collect(Collectors.toList());
                    return Mono.just(TrackingResponse.builder()
                            .trackingCode(trackingCode)
                            .currentStatus(detail.getStatus())
                            .events(events)
                            .build());
                });
    }

    @Override
    public Mono<String> getLabelUrl(String trackingCode) {
        ShipmentProperties.Ghn cfg = properties.getGhn();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHN credentials not configured"));
        }

        return webClient.post()
                .uri(cfg.getBaseUrl() + "/v2/a5/gen-token")
                .header("Token", cfg.getToken())
                .header("ShopId", cfg.getShopId())
                .bodyValue(Map.of("order_codes", List.of(trackingCode)))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<GhnApiResponse<GhnGenTokenData>>() {})
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getData() == null) {
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHN gen-token: " + resp.getMessage()));
                    }
                    String labelUrl = cfg.getBaseUrl().replace("/shiip/public-api", "")
                            + "/a5/public-api/printA5?token=" + resp.getData().getToken();
                    return Mono.just(labelUrl);
                });
    }

    @Override
    public Mono<Void> cancelShipment(String trackingCode) {
        ShipmentProperties.Ghn cfg = properties.getGhn();
        if (!cfg.isConfigured()) {
            return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_NOT_CONFIGURED, "GHN credentials not configured"));
        }

        return webClient.post()
                .uri(cfg.getBaseUrl() + "/v2/switch-status/cancel")
                .header("Token", cfg.getToken())
                .header("ShopId", cfg.getShopId())
                .bodyValue(Map.of("order_codes", List.of(trackingCode)))
                .retrieve()
                .bodyToMono(new ParameterizedTypeReference<GhnApiResponse<Object>>() {})
                .flatMap(resp -> {
                    if (!resp.isSuccess()) {
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CARRIER_ERROR,
                                "GHN cancel: " + resp.getMessage()));
                    }
                    return Mono.<Void>empty();
                });
    }

    private int carrierOption(ShipmentOrder order, String key, int defaultValue) {
        if (order.getCarrierOptions() == null) return defaultValue;
        Object val = order.getCarrierOptions().get(key);
        return val instanceof Number n ? n.intValue() : defaultValue;
    }

    private OffsetDateTime parseGhnDate(String dateStr) {
        if (dateStr == null || dateStr.isBlank()) return null;
        try {
            return OffsetDateTime.parse(dateStr, DateTimeFormatter.ISO_OFFSET_DATE_TIME);
        } catch (Exception e) {
            log.debug("Could not parse GHN date '{}': {}", dateStr, e.getMessage());
            return null;
        }
    }
}
