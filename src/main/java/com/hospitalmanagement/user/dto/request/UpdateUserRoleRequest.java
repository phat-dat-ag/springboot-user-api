package com.hospitalmanagement.user.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record UpdateUserRoleRequest(
        @NotNull
        @Min(1)
        @Max(4)
        Short role,

        @NotNull
        @Min(1)
        @Max(4)
        Short expectedRole
) {
}
