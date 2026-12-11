package com.hospitalmanagement.user.service.impl;

import com.hospitalmanagement.user.common.exception.BusinessException;
import com.hospitalmanagement.user.common.exception.ErrorCode;
import com.hospitalmanagement.user.dto.UserDTO;
import com.hospitalmanagement.user.dto.response.InternalUserResponse;
import com.hospitalmanagement.user.dto.response.PageResponse;
import com.hospitalmanagement.user.dto.response.UserResponse;
import com.hospitalmanagement.user.entity.User;
import com.hospitalmanagement.user.repository.UserRepository;
import com.hospitalmanagement.user.service.UserManagementService;
import com.hospitalmanagement.user.specification.UserSpecification;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@Slf4j
public class UserManagementServiceImpl implements UserManagementService {

    private static final short ADMIN_ROLE = 5;

    private final UserRepository userRepository;

    @Override
    public PageResponse<UserDTO> getAllUsers(
            int page,
            int size,
            boolean isActivated,
            String usernamePattern,
            String emailPattern
    ) {
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "createdAt", "id")
        );

        Specification<@NonNull User> specification = Specification
                .where(UserSpecification.hasActivated(isActivated))
                .and(UserSpecification.usernameContains(usernamePattern))
                .and(UserSpecification.emailContains(emailPattern));

        Page<@NonNull UserDTO> userPage = userRepository
                .findAll(specification, pageable)
                .map(this::toDto);

        log.atDebug()
                .addKeyValue("event", "users.list.completed")
                .addKeyValue("resultCount", userPage.getNumberOfElements())
                .log("User search completed");

        return PageResponse.from(userPage);
    }

    private User findUserOrThrow(UUID uuid) {
        Optional<User> optionalUser = userRepository.findById(uuid);

        if (optionalUser.isEmpty()) {
            log.debug("User lookup returned no account");

            throw new BusinessException(ErrorCode.USER_NOT_FOUND);
        }

        return optionalUser.get();
    }

    @Override
    public UserResponse getUser(UUID uuid) {
        User user = findUserOrThrow(uuid);

        log.debug("User lookup completed");

        return new UserResponse(toDto(user));
    }

    private UserDTO toDto(User user) {
        return new UserDTO(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.isActivated(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getRole()
        );
    }

    @Override
    public InternalUserResponse getInternalUser(UUID uuid) {
        User user = findUserOrThrow(uuid);

        log.debug("Internal user lookup completed");

        return new InternalUserResponse(new InternalUserResponse.Account(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.isActivated(),
                user.getCreatedAt(),
                user.getUpdatedAt(),
                user.getRole()
        ));
    }

    private void validateActivationStatus(boolean currentStatus, boolean newStatus) {
        if (currentStatus == newStatus) {
            log.debug("Activation update rejected: status unchanged");

            if (currentStatus) {
                throw new BusinessException(ErrorCode.USER_MANAGEMENT_ACTIVATION_ACTIVATED);
            } else {
                throw new BusinessException(ErrorCode.USER_MANAGEMENT_ACTIVATION_DEACTIVATED);
            }
        }
    }

    @Override
    @Transactional
    public void updateUserActivation(UUID uuid, boolean newActivationStatus) {
        User user = userRepository.findForUpdateById(uuid)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        validateActivationStatus(user.isActivated(), newActivationStatus);

        user.setActivated(newActivationStatus);

        userRepository.save(user);

        log.atInfo()
                .addKeyValue("event", "users.activation.updated")
                .log("User activation updated");
    }

    @Override
    public void requireActiveAdministrator(UUID actor) {
        boolean activeAdministrator = userRepository.findById(actor)
                .filter(User::isActivated)
                .filter(user -> user.getRole() == ADMIN_ROLE)
                .isPresent();

        if (!activeAdministrator) {
            throw new BusinessException(ErrorCode.USER_ADMIN_REQUIRED);
        }
    }

    @Override
    @Transactional
    public UserResponse updateRole(UUID actor, UUID id, short role, short expectedRole) {
        requireActiveAdministrator(actor);

        User user = userRepository.findForUpdateById(id)
                .orElseThrow(() -> new BusinessException(ErrorCode.USER_NOT_FOUND));

        if (user.getRole() == ADMIN_ROLE || role < 1 || role >= ADMIN_ROLE) {
            throw new BusinessException(ErrorCode.USER_ROLE_PROTECTED);
        }

        if (user.getRole() != expectedRole) {
            throw new BusinessException(ErrorCode.USER_ROLE_CONFLICT);
        }

        if (user.getRole() != role) {
            user.setRole(role);
            userRepository.flush();

            log.atInfo()
                    .addKeyValue("event", "users.role.updated")
                    .log("User role updated");
        }

        return new UserResponse(toDto(user));
    }
}
