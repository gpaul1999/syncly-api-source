package com.syncly.synclyapisource.auth.service;

import com.syncly.synclyapisource.auth.dto.ChangePasswordRequest;
import com.syncly.synclyapisource.auth.dto.LoginRequest;
import com.syncly.synclyapisource.auth.dto.RegisterRequest;
import com.syncly.synclyapisource.auth.dto.TokenResponse;
import com.syncly.synclyapisource.auth.entity.User;
import com.syncly.synclyapisource.auth.repository.UserRepository;
import com.syncly.synclyapisource.auth.security.JwtUtil;
import com.syncly.synclyapisource.auth.service.impl.AuthServiceImpl;
import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    @Mock private UserRepository  userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtUtil         jwtUtil;

    @InjectMocks private AuthServiceImpl authService;

    // ── register ──────────────────────────────────────────────────────────────

    @Test
    void register_withNewEmail_savesUserAndReturnsTokens() {
        when(userRepository.existsByEmail("new@example.com")).thenReturn(Mono.just(false));
        when(passwordEncoder.encode("password")).thenReturn("hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(jwtUtil.generateAccessToken(anyString())).thenReturn("access-token");
        when(jwtUtil.generateRefreshToken(anyString())).thenReturn("refresh-token");
        when(jwtUtil.getAccessExpiresIn()).thenReturn(3600L);

        StepVerifier.create(authService.register(new RegisterRequest("new@example.com", "password")))
                .assertNext(r -> {
                    assertThat(r.getAccessToken()).isEqualTo("access-token");
                    assertThat(r.getRefreshToken()).isEqualTo("refresh-token");
                })
                .verifyComplete();

        verify(userRepository).save(argThat(u ->
                u.getEmail().equals("new@example.com") &&
                u.getPasswordHash().equals("hashed")));
    }

    @Test
    void register_withExistingEmail_throwsAuthEmailAlreadyExists() {
        when(userRepository.existsByEmail("exists@example.com")).thenReturn(Mono.just(true));

        StepVerifier.create(authService.register(new RegisterRequest("exists@example.com", "pw")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_EMAIL_ALREADY_EXISTS)
                .verify();

        verify(userRepository, never()).save(any());
    }

    // ── login ─────────────────────────────────────────────────────────────────

    @Test
    void login_withCorrectCredentials_returnsTokens() {
        User user = activeUser();
        when(userRepository.findByEmailAndDeletedAtIsNull("user@example.com"))
                .thenReturn(Mono.just(user));
        when(passwordEncoder.matches("correct", "hashed")).thenReturn(true);
        when(jwtUtil.generateAccessToken(user.getId().toString())).thenReturn("access");
        when(jwtUtil.generateRefreshToken(user.getId().toString())).thenReturn("refresh");
        when(jwtUtil.getAccessExpiresIn()).thenReturn(3600L);

        StepVerifier.create(authService.login(new LoginRequest("user@example.com", "correct")))
                .assertNext(r -> assertThat(r.getAccessToken()).isEqualTo("access"))
                .verifyComplete();
    }

    @Test
    void login_withWrongPassword_throwsInvalidCredentials() {
        User user = activeUser();
        when(userRepository.findByEmailAndDeletedAtIsNull("user@example.com"))
                .thenReturn(Mono.just(user));
        when(passwordEncoder.matches("wrong", "hashed")).thenReturn(false);

        StepVerifier.create(authService.login(new LoginRequest("user@example.com", "wrong")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_INVALID_CREDENTIALS)
                .verify();
    }

    @Test
    void login_withUnknownEmail_throwsInvalidCredentials() {
        when(userRepository.findByEmailAndDeletedAtIsNull("nobody@example.com"))
                .thenReturn(Mono.empty());

        StepVerifier.create(authService.login(new LoginRequest("nobody@example.com", "pw")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_INVALID_CREDENTIALS)
                .verify();
    }

    // ── refreshToken ─────────────────────────────────────────────────────────

    @Test
    void refreshToken_withValidToken_returnsNewTokens() {
        User user = activeUser();
        when(jwtUtil.validateRefreshToken("valid-refresh")).thenReturn(user.getId().toString());
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));
        when(jwtUtil.generateAccessToken(user.getId().toString())).thenReturn("new-access");
        when(jwtUtil.generateRefreshToken(user.getId().toString())).thenReturn("new-refresh");
        when(jwtUtil.getAccessExpiresIn()).thenReturn(3600L);

        StepVerifier.create(authService.refreshToken("valid-refresh"))
                .assertNext(r -> {
                    assertThat(r.getAccessToken()).isEqualTo("new-access");
                    assertThat(r.getRefreshToken()).isEqualTo("new-refresh");
                })
                .verifyComplete();
    }

    @Test
    void refreshToken_withInvalidToken_throwsAuthTokenInvalid() {
        when(jwtUtil.validateRefreshToken("bad-token"))
                .thenThrow(new RuntimeException("invalid"));

        StepVerifier.create(authService.refreshToken("bad-token"))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_TOKEN_INVALID)
                .verify();
    }

    @Test
    void refreshToken_withDeletedUser_throwsAuthTokenInvalid() {
        User deleted = activeUser();
        deleted.setDeletedAt(OffsetDateTime.now());

        when(jwtUtil.validateRefreshToken("token")).thenReturn(deleted.getId().toString());
        when(userRepository.findById(deleted.getId())).thenReturn(Mono.just(deleted));

        StepVerifier.create(authService.refreshToken("token"))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_TOKEN_INVALID)
                .verify();
    }

    // ── changePassword ────────────────────────────────────────────────────────

    @Test
    void changePassword_withCorrectCurrentPassword_updatesHash() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));
        when(passwordEncoder.matches("oldPass1", "hashed")).thenReturn(true);
        when(passwordEncoder.encode("newPass1")).thenReturn("new-hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(authService.changePassword(user.getId(),
                        new ChangePasswordRequest("oldPass1", "newPass1")))
                .verifyComplete();

        verify(userRepository).save(argThat(u -> "new-hashed".equals(u.getPasswordHash())));
    }

    @Test
    void changePassword_withWrongCurrentPassword_throwsWrongCurrentPassword() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));
        when(passwordEncoder.matches("wrongPass", "hashed")).thenReturn(false);

        StepVerifier.create(authService.changePassword(user.getId(),
                        new ChangePasswordRequest("wrongPass", "newPass1")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_WRONG_CURRENT_PASSWORD)
                .verify();

        verify(userRepository, never()).save(any());
    }

    @Test
    void changePassword_withSamePassword_throwsAuthSamePassword() {
        User user = activeUser();

        StepVerifier.create(authService.changePassword(user.getId(),
                        new ChangePasswordRequest("samePass1", "samePass1")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_SAME_PASSWORD)
                .verify();

        verifyNoInteractions(userRepository);
    }

    @Test
    void changePassword_withUnknownUserId_throwsUserNotFound() {
        UUID ghostId = UUID.randomUUID();
        when(userRepository.findById(ghostId)).thenReturn(Mono.empty());

        StepVerifier.create(authService.changePassword(ghostId,
                        new ChangePasswordRequest("oldPass1", "newPass1")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_USER_NOT_FOUND)
                .verify();
    }

    // ── getProfile ────────────────────────────────────────────────────────────

    @Test
    void getProfile_withActiveUser_returnsEmailPlanAndCreatedAt() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));

        StepVerifier.create(authService.getProfile(user.getId()))
                .assertNext(p -> {
                    assertThat(p.getId()).isEqualTo(user.getId());
                    assertThat(p.getEmail()).isEqualTo("user@example.com");
                    assertThat(p.getPlan()).isEqualTo("free");
                })
                .verifyComplete();
    }

    @Test
    void getProfile_withUnknownId_throwsUserNotFound() {
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Mono.empty());

        StepVerifier.create(authService.getProfile(id))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_USER_NOT_FOUND)
                .verify();
    }

    @Test
    void getProfile_withSoftDeletedUser_throwsUserNotFound() {
        User deleted = activeUser();
        deleted.setDeletedAt(OffsetDateTime.now());
        when(userRepository.findById(deleted.getId())).thenReturn(Mono.just(deleted));

        StepVerifier.create(authService.getProfile(deleted.getId()))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_USER_NOT_FOUND)
                .verify();
    }

    // ── updateProfile ─────────────────────────────────────────────────────────

    @Test
    void updateProfile_withSameEmail_skipsDbWriteAndReturnsProfile() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));

        StepVerifier.create(authService.updateProfile(user.getId(),
                        new com.syncly.synclyapisource.auth.dto.UpdateProfileRequest() {{
                            setEmail("user@example.com"); // same as current
                        }}))
                .assertNext(p -> assertThat(p.getEmail()).isEqualTo("user@example.com"))
                .verifyComplete();

        verify(userRepository, never()).save(any());
    }

    @Test
    void updateProfile_withNewEmail_checksDuplicateAndSaves() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));
        when(userRepository.existsByEmail("new@example.com")).thenReturn(Mono.just(false));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        var req = new com.syncly.synclyapisource.auth.dto.UpdateProfileRequest();
        req.setEmail("new@example.com");

        StepVerifier.create(authService.updateProfile(user.getId(), req))
                .assertNext(p -> assertThat(p.getEmail()).isEqualTo("new@example.com"))
                .verifyComplete();

        verify(userRepository).save(argThat(u -> "new@example.com".equals(u.getEmail())));
    }

    @Test
    void updateProfile_withTakenEmail_throwsEmailAlreadyExists() {
        User user = activeUser();
        when(userRepository.findById(user.getId())).thenReturn(Mono.just(user));
        when(userRepository.existsByEmail("taken@example.com")).thenReturn(Mono.just(true));

        var req = new com.syncly.synclyapisource.auth.dto.UpdateProfileRequest();
        req.setEmail("taken@example.com");

        StepVerifier.create(authService.updateProfile(user.getId(), req))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.AUTH_EMAIL_ALREADY_EXISTS)
                .verify();

        verify(userRepository, never()).save(any());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private User activeUser() {
        return User.builder()
                .id(UUID.randomUUID())
                .email("user@example.com")
                .passwordHash("hashed")
                .plan("free")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }
}
