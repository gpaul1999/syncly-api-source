package com.syncly.synclyapisource.common.email;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("app.email.resend")
@Data
public class ResendProperties {

    private String apiKey;
    private String from = "Syncly <noreply@syncly.app>";
}
