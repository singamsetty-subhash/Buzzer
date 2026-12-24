package com.buzzerx.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public class AuthDtos {
    public record RegisterRequest(
            @NotBlank @Size(min = 2, max = 160) String fullName,
            @NotBlank @Email @Size(max = 160) String email,
            @NotBlank @Size(min = 8, max = 100) String password,
            @NotBlank @Size(min = 2, max = 64) String studentId,
            @Size(max = 180) String college,
            @NotBlank @Size(min = 2, max = 120) String department,
            @Size(max = 40) String phone,
            @Size(max = 20) String yearOfStudy
    ) {}

    public record LoginRequest(
            @NotBlank @Email String email,
            @NotBlank String password
    ) {}

    public record UserInfo(
            Long id,
            String email,
            String fullName,
            String role,
            String accountStatus,
            String studentId,
            String college,
            String department,
            String phone,
            String yearOfStudy
    ) {}

    public record AuthResponse(
            String token,
            String tokenType,
            long expiresInMs,
            UserInfo user
    ) {}
}
