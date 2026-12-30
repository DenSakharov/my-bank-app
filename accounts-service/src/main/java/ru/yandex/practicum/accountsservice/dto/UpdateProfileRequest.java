package ru.yandex.practicum.accountsservice.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

public record UpdateProfileRequest(
        @NotBlank
        @Size(max = 200)
        String name,

        @NotNull
        LocalDate birthdate
) {
}