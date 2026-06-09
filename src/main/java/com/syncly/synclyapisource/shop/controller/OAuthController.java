package com.syncly.synclyapisource.shop.controller;

import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.shop.service.ShopService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/oauth")
@RequiredArgsConstructor
@Slf4j
public class OAuthController {

    private final ShopService shopService;

    @Value("${app.frontend-url}")
    private String frontendUrl;

    /**
     * Public endpoint — platform redirects the seller's browser here after OAuth.
     *
     * Shopee callback: ?state=xxx&code=xxx&shop_id=xxx
     * TikTok callback: ?code=xxx&state=xxx
     */
    @GetMapping("/{platform}/callback")
    public Mono<Void> handleCallback(
            @PathVariable String platform,
            @RequestParam String code,
            @RequestParam(required = false) String state,
            @RequestParam(value = "shop_id", required = false) String shopId,
            ServerHttpResponse response) {

        Platform p = Platform.valueOf(platform.toUpperCase());

        return shopService.handleCallback(p, code, state, shopId)
                .flatMap(shop -> redirect(response, HttpStatus.FOUND,
                        frontendUrl + "/shops/connected"
                                + "?shop_id=" + shop.getId()
                                + "&platform=" + platform
                                + "&shop_name=" + URLEncoder.encode(
                                shop.getShopName() != null ? shop.getShopName() : "", StandardCharsets.UTF_8)))
                .onErrorResume(e -> {
                    log.warn("OAuth callback failed for platform {}: {}", platform, e.getMessage());
                    return redirect(response, HttpStatus.FOUND,
                            frontendUrl + "/shops/connect-error?message="
                                    + URLEncoder.encode(e.getMessage(), StandardCharsets.UTF_8));
                });
    }

    private Mono<Void> redirect(ServerHttpResponse response, HttpStatus status, String url) {
        response.setStatusCode(status);
        response.getHeaders().setLocation(URI.create(url));
        return response.setComplete();
    }
}
