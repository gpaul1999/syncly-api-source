package com.syncly.synclyapisource.auth.repository;

import com.syncly.synclyapisource.auth.entity.User;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface UserRepository extends R2dbcRepository<User, UUID> {

    Mono<User> findByEmailAndDeletedAtIsNull(String email);

    Mono<Boolean> existsByEmail(String email);
}
