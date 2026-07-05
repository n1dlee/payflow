package com.payflow.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

// Bean Validation here only checks *format* (blank, email shape, password
// length). Business rules like "email must be unique" belong in the service
// layer, not on the DTO — that check needs a database lookup, which isn't
// what @Valid is for. There is deliberately no `role` field here — see the
// comment on User.role for why self-registration can never request ADMIN.
public record UserCreateRequest(
        @NotBlank(message = "fullName must not be blank")
        String fullName,

        @NotBlank(message = "email must not be blank")
        @Email(message = "email must be a valid email address")
        String email,

        String phone,

        @NotBlank(message = "password must not be blank")
        @Size(min = 8, message = "password must be at least 8 characters")
        String password
) {
}
