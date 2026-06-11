package com.syncly.synclyapisource.auth.dto;

import com.syncly.synclyapisource.auth.entity.User;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class UserProfileResponse {

    private UUID id;
    private String email;
    private String plan;
    private OffsetDateTime createdAt;

    public static UserProfileResponse from(User u) {
        return UserProfileResponse.builder()
                .id(u.getId())
                .email(u.getEmail())
                .plan(u.getPlan())
                .createdAt(u.getCreatedAt())
                .build();
    }
}
