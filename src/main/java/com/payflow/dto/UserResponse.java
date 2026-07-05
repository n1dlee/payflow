package com.payflow.dto;

import com.payflow.entity.UserStatus;

import java.time.Instant;

public record UserResponse(
        Long id,
        String fullName,
        String email,
        String phone,
        UserStatus status,
        Instant createdAt
) {
}
