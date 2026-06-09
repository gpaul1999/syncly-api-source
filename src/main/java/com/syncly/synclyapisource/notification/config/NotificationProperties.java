package com.syncly.synclyapisource.notification.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "app.notification")
@Data
public class NotificationProperties {

    private Telegram telegram = new Telegram();
    private Zalo zalo = new Zalo();

    @Data
    public static class Telegram {
        private String botToken = "";
        private String apiUrl = "https://api.telegram.org";

        public boolean isConfigured() {
            return botToken != null && !botToken.isBlank();
        }
    }

    @Data
    public static class Zalo {
        private String accessToken = "";
        private String apiUrl = "https://openapi.zalo.me";

        public boolean isConfigured() {
            return accessToken != null && !accessToken.isBlank();
        }
    }
}
