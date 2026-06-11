package com.syncly.synclyapisource.shipment.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.shipment")
@Data
public class ShipmentProperties {

    private Ghn ghn = new Ghn();
    private Ghtk ghtk = new Ghtk();

    @Data
    public static class Ghn {
        private String token = "";
        private String shopId = "";
        private String baseUrl = "https://dev-online-gateway.ghn.vn/shiip/public-api";
        private String webhookSecret = "";

        public boolean isConfigured() {
            return token != null && !token.isBlank() && shopId != null && !shopId.isBlank();
        }
    }

    @Data
    public static class Ghtk {
        private String token = "";
        private String baseUrl = "https://services.giaohangtietkiem.vn";
        private String pickName = "";
        private String pickAddress = "";
        private String pickProvince = "";
        private String pickDistrict = "";
        private String pickPhone = "";
        private String webhookSecret = "";

        public boolean isConfigured() {
            return token != null && !token.isBlank();
        }
    }
}
