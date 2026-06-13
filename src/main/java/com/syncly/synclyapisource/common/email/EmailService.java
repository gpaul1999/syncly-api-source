package com.syncly.synclyapisource.common.email;

import reactor.core.publisher.Mono;

public interface EmailService {

    Mono<Void> sendPasswordResetEmail(String toEmail, String name, String resetLink);
}
