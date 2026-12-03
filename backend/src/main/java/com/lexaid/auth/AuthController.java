package com.lexaid.auth;

import com.lexaid.auth.dto.LoginRequest;
import com.lexaid.auth.dto.LoginResponse;
import com.lexaid.auth.dto.ProfileUpdateRequest;
import com.lexaid.auth.dto.RegisterRequest;
import com.lexaid.auth.dto.UserVO;
import com.lexaid.common.Result;
import com.lexaid.common.UserContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证接口
 */
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final EmailAuthService emailAuth;

    @PostMapping("/register")
    public Result<UserVO> register(@Valid @RequestBody RegisterRequest req) {
        return Result.ok(authService.register(req));
    }

    public record EmailRequest(@NotBlank @Email String email) {}
    public record TokenRequest(@NotBlank String token) {}
    public record PasswordResetRequest(@NotBlank String token,
                                       @NotBlank @Size(min = 6, max = 50) String password) {}

    @PostMapping("/resend-verification")
    public Result<Void> resendVerification(@Valid @RequestBody EmailRequest req) {
        emailAuth.resendVerification(req.email());
        return Result.ok();
    }

    @PostMapping("/verify-email")
    public Result<Void> verifyEmail(@Valid @RequestBody TokenRequest req) {
        emailAuth.verify(req.token());
        return Result.ok();
    }

    @PostMapping("/forgot-password")
    public Result<Void> forgotPassword(@Valid @RequestBody EmailRequest req) {
        emailAuth.requestReset(req.email());
        return Result.ok();
    }

    @PostMapping("/reset-password")
    public Result<Void> resetPassword(@Valid @RequestBody PasswordResetRequest req) {
        emailAuth.resetPassword(req.token(), req.password());
        return Result.ok();
    }

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return Result.ok(authService.login(req));
    }

    @GetMapping("/me")
    public Result<UserVO> me() {
        return Result.ok(authService.me(UserContext.userId()));
    }

    @PutMapping("/me")
    public Result<UserVO> updateMe(@Valid @RequestBody ProfileUpdateRequest req) {
        return Result.ok(authService.updateProfile(UserContext.userId(), req));
    }
}
