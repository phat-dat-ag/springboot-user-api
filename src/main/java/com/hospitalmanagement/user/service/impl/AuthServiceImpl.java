package com.hospitalmanagement.user.service.impl;

import com.hospitalmanagement.user.common.exception.BusinessException;
import com.hospitalmanagement.user.common.exception.ErrorCode;
import com.hospitalmanagement.user.dto.request.LoginRequest;
import com.hospitalmanagement.user.dto.request.RefreshTokenRequest;
import com.hospitalmanagement.user.dto.response.LoginResponse;
import com.hospitalmanagement.user.dto.response.RefreshTokenResponse;
import com.hospitalmanagement.user.entity.RefreshToken;
import com.hospitalmanagement.user.security.jwt.user.JwtTokenService;
import com.hospitalmanagement.user.service.RefreshTokenService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import com.hospitalmanagement.user.dto.request.RegisterAccountRequest;
import com.hospitalmanagement.user.dto.response.RegisterAccountResponse;
import com.hospitalmanagement.user.entity.User;
import com.hospitalmanagement.user.repository.UserRepository;
import com.hospitalmanagement.user.service.AuthService;
import org.springframework.transaction.annotation.Transactional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.Locale;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    private final RefreshTokenService refreshTokenService;
    private final JwtTokenService jwtTokenService;

    @Override
    @Transactional
    public RegisterAccountResponse registerAccount(RegisterAccountRequest registerAccountRequest) {

        String email = registerAccountRequest.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmail(email)) {
            log.debug("Registration rejected: email already registered");

            throw new BusinessException(ErrorCode.USER_EMAIL_ALREADY_EXISTS);
        }

        String username = registerAccountRequest.username().trim();

        if (userRepository.existsByUsername(username)) {
            log.debug("Registration rejected: username already registered");

            throw new BusinessException(ErrorCode.USER_USERNAME_ALREADY_EXISTS);
        }

        String passwordHash =
                passwordEncoder.encode(registerAccountRequest.password());

        User user = new User(username, email, passwordHash);
        user.setActivated(!Boolean.TRUE.equals(registerAccountRequest.staffApplication()));

        User savedUser = userRepository.save(user);

        log.atInfo().addKeyValue("event", "auth.registration.succeeded").log("Account registered");

        return new RegisterAccountResponse(
                savedUser.getId(),
                savedUser.getUsername(),
                savedUser.getEmail(),
                savedUser.isActivated()
        );
    }

    private User retrieveActivatedAccount(String identifier, String password) {

        User user;

        if (identifier.contains("@")) {
            user = userRepository.findByEmail(identifier.toLowerCase(Locale.ROOT)).orElse(null);
        } else {
            user = userRepository.findByUsername(identifier).orElse(null);
        }

        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            log.debug("Login rejected: invalid credentials");

            throw new BusinessException(ErrorCode.USER_INVALID_CREDENTIALS);
        }

        if (!user.isActivated()) {
            log.debug("Login rejected: account inactive");

            throw new BusinessException(ErrorCode.USER_ACCOUNT_NOT_ACTIVATED);
        }

        return user;
    }

    @Override
    @Transactional
    public LoginResponse login(LoginRequest loginRequest) {

        String identifier = loginRequest.usernameOrEmail().trim();

        User user = retrieveActivatedAccount(identifier, loginRequest.password());

        JwtTokenService.GeneratedAccessToken accessToken = jwtTokenService.generateAccessToken(user);

        String rawRefreshToken = refreshTokenService.createAndSaveRefreshToken(user);

        log.atInfo().addKeyValue("event", "auth.login.succeeded").log("User authenticated");

        return new LoginResponse(
                "Bearer",
                accessToken.token(),
                rawRefreshToken,
                accessToken.expiresIn()
        );
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RefreshTokenResponse refreshToken(RefreshTokenRequest refreshTokenRequest) {
        RefreshToken oldRefreshToken =
                refreshTokenService.findRefreshTokenByRawToken(refreshTokenRequest.refreshToken());

        if (!oldRefreshToken.getUser().isActivated()) {
            throw new BusinessException(ErrorCode.USER_ACCOUNT_NOT_ACTIVATED);
        }

        String newRawRefreshToken = refreshTokenService.refreshToken(oldRefreshToken);

        JwtTokenService.GeneratedAccessToken accessToken
                = jwtTokenService.generateAccessToken(oldRefreshToken.getUser());

        log.atInfo().addKeyValue("event", "auth.refresh.succeeded").log("Refresh token rotated");

        return new RefreshTokenResponse(
                accessToken.token(),
                newRawRefreshToken,
                accessToken.expiresIn()
        );
    }

    @Override
    @Transactional
    public void logout(String refreshToken) {
        RefreshToken oldRefreshToken = refreshTokenService.findRefreshTokenByRawToken(refreshToken);

        refreshTokenService.validateRefreshToken(oldRefreshToken);

        log.atInfo().addKeyValue("event", "auth.logout.succeeded").log("Refresh session revoked");

        refreshTokenService.revokeToken(oldRefreshToken);
    }
}
