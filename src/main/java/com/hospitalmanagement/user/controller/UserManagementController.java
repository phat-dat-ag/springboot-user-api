package com.hospitalmanagement.user.controller;

import com.hospitalmanagement.user.common.controller.BaseController;
import com.hospitalmanagement.user.common.response.APIResponse;
import com.hospitalmanagement.user.dto.UserDTO;
import com.hospitalmanagement.user.dto.request.UpdateUserActivationRequest;
import com.hospitalmanagement.user.dto.request.UpdateUserRoleRequest;
import com.hospitalmanagement.user.dto.response.PageResponse;
import com.hospitalmanagement.user.dto.response.UserResponse;
import com.hospitalmanagement.user.service.UserManagementService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.UUID;

@RestController
@RequestMapping("/admin/users")
@RequiredArgsConstructor
@Slf4j
public class UserManagementController extends BaseController {

    private final UserManagementService userManagementService;

    @GetMapping
    public ResponseEntity<@NonNull APIResponse<PageResponse<UserDTO>>> getAllUsers(
            @AuthenticationPrincipal
            Jwt jwt,

            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "Page must be greater than or equal to 0")
            int page,

            @RequestParam(defaultValue = "10")
            @Min(value = 1, message = "Size must be greater than 0")
            @Max(value = 100, message = "Size must not exceed 100")
            int size,

            @RequestParam(defaultValue = "false")
            boolean isActivated,

            @RequestParam(required = false)
            @Size(max = 100)
            String usernamePattern,

            @RequestParam(required = false)
            @Size(max = 100)
            String emailPattern
    ) {
        userManagementService.requireActiveAdministrator(UUID.fromString(jwt.getSubject()));

        return success(userManagementService.getAllUsers(
                page,
                size,
                isActivated,
                usernamePattern,
                emailPattern
        ));
    }

    @GetMapping("/{id}")
    public ResponseEntity<@NonNull APIResponse<UserResponse>> getUser(
            @AuthenticationPrincipal
            Jwt jwt,

            @PathVariable
            UUID id
    ) {
        userManagementService.requireActiveAdministrator(UUID.fromString(jwt.getSubject()));

        log.debug("User lookup requested");

        UserResponse response = userManagementService.getUser(id);

        log.debug("User lookup completed");

        return success(response);
    }

    @PatchMapping("{id}/activation")
    public ResponseEntity<@NonNull APIResponse<Void>> updateUserActivation(
            @AuthenticationPrincipal
            Jwt jwt,

            @PathVariable
            UUID id,

            @Valid
            @RequestBody
            UpdateUserActivationRequest updateUserActivationRequest
    ) {
        userManagementService.requireActiveAdministrator(UUID.fromString(jwt.getSubject()));

        log.debug("User activation update requested");

        userManagementService.updateUserActivation(id, updateUserActivationRequest.isActivated());

        log.debug("User activation update completed");

        return successWithoutContent();
    }

    @PatchMapping("/{id}/role")
    public ResponseEntity<@NonNull APIResponse<UserResponse>> updateRole(
            @AuthenticationPrincipal
            Jwt jwt,

            @PathVariable
            UUID id,

            @Valid
            @RequestBody
            UpdateUserRoleRequest request
    ) {
        UserResponse response = userManagementService.updateRole(
                UUID.fromString(jwt.getSubject()),
                id,
                request.role(),
                request.expectedRole()
        );

        return success(response);
    }
}
