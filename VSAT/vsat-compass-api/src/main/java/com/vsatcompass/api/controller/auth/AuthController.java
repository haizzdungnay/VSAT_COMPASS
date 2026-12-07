package com.vsatcompass.api.controller.auth;

import com.vsatcompass.api.dto.common.ApiResponse;
import com.vsatcompass.api.dto.request.AuthRequest;
import com.vsatcompass.api.dto.request.LeaderboardOptInRequest;
import com.vsatcompass.api.dto.response.AuthResponse;
import com.vsatcompass.api.dto.response.LeaderboardMeResponse;
import com.vsatcompass.api.service.AuthService;
import com.vsatcompass.api.service.LeaderboardService;
import com.vsatcompass.api.util.SecurityUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Đăng ký, đăng nhập, quản lý token")
public class AuthController {

    private final AuthService authService;
    private final LeaderboardService leaderboardService;

    @PostMapping("/register")
    @Operation(summary = "AU-01: Đăng ký tài khoản mới")
    public ResponseEntity<ApiResponse<AuthResponse.TokenPair>> register(
            @Valid @RequestBody AuthRequest.Register request) {
        AuthResponse.TokenPair result = authService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(result, "Đăng ký thành công"));
    }

    @PostMapping("/login")
    @Operation(summary = "AU-02: Đăng nhập")
    public ResponseEntity<ApiResponse<AuthResponse.TokenPair>> login(
            @Valid @RequestBody AuthRequest.Login request) {
        AuthResponse.TokenPair result = authService.login(request);
        return ResponseEntity.ok(ApiResponse.success(result, "Đăng nhập thành công"));
    }

    @PostMapping("/refresh")
    @Operation(summary = "AU-03: Làm mới access token")
    public ResponseEntity<ApiResponse<AuthResponse.TokenPair>> refreshToken(
            @Valid @RequestBody AuthRequest.RefreshToken request) {
        AuthResponse.TokenPair result = authService.refreshToken(request);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PostMapping("/logout")
    @Operation(summary = "AU-04: Đăng xuất")
    public ResponseEntity<ApiResponse<Void>> logout(
            @Valid @RequestBody AuthRequest.RefreshToken request) {
        authService.logout(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Đăng xuất thành công"));
    }

    @GetMapping("/me")
    @Operation(summary = "AU-07: Lấy thông tin user đang đăng nhập")
    public ResponseEntity<ApiResponse<AuthResponse.UserInfo>> getMe() {
        Long userId = SecurityUtils.getCurrentUserId();
        AuthResponse.UserInfo result = authService.getMe(userId);
        return ResponseEntity.ok(ApiResponse.success(result));
    }

    @PutMapping("/me")
    @Operation(summary = "AU-08: Cập nhật hồ sơ cá nhân")
    public ResponseEntity<ApiResponse<AuthResponse.UserInfo>> updateProfile(
            @Valid @RequestBody AuthRequest.UpdateProfile request) {
        Long userId = SecurityUtils.getCurrentUserId();
        AuthResponse.UserInfo result = authService.updateProfile(userId, request);
        return ResponseEntity.ok(ApiResponse.success(result, "Cập nhật hồ sơ thành công"));
    }

    @PutMapping("/me/password")
    @Operation(summary = "AU-09: Đổi mật khẩu")
    public ResponseEntity<ApiResponse<Void>> changePassword(
            @Valid @RequestBody AuthRequest.ChangePassword request) {
        Long userId = SecurityUtils.getCurrentUserId();
        authService.changePassword(userId, request);
        return ResponseEntity.ok(ApiResponse.success(null, "Đổi mật khẩu thành công"));
    }

    @PostMapping("/forgot-password")
    @Operation(summary = "AUTH-1: Yêu cầu đặt lại mật khẩu qua email")
    public ResponseEntity<ApiResponse<Void>> forgotPassword(
            @Valid @RequestBody AuthRequest.ForgotPassword request) {
        authService.forgotPassword(request);
        return ResponseEntity.ok(ApiResponse.success(null,
                "Nếu email tồn tại trong hệ thống, hướng dẫn đặt lại mật khẩu đã được gửi"));
    }

    @PostMapping("/reset-password")
    @Operation(summary = "AUTH-1: Đặt lại mật khẩu bằng token")
    public ResponseEntity<ApiResponse<Void>> resetPassword(
            @Valid @RequestBody AuthRequest.ResetPassword request) {
        authService.resetPassword(request);
        return ResponseEntity.ok(ApiResponse.success(null, "Đặt lại mật khẩu thành công"));
    }

    @PostMapping("/verify-email/send")
    @Operation(summary = "AUTH-1: Gửi mã OTP xác thực email")
    public ResponseEntity<ApiResponse<Void>> sendEmailVerification() {
        Long userId = SecurityUtils.getCurrentUserId();
        authService.sendEmailVerification(userId);
        return ResponseEntity.ok(ApiResponse.success(null, "Đã gửi mã OTP xác thực tới email của bạn"));
    }

    @PostMapping("/verify-email/confirm")
    @Operation(summary = "AUTH-1: Xác nhận mã OTP email")
    public ResponseEntity<ApiResponse<AuthResponse.UserInfo>> confirmEmailVerification(
            @Valid @RequestBody AuthRequest.VerifyEmailConfirm request) {
        Long userId = SecurityUtils.getCurrentUserId();
        AuthResponse.UserInfo updated = authService.confirmEmailVerification(userId, request);
        return ResponseEntity.ok(ApiResponse.success(updated, "Xác thực email thành công"));
    }

    @PostMapping("/google")
    @Operation(summary = "AUTH-1: Đăng nhập bằng Google ID Token")
    public ResponseEntity<ApiResponse<AuthResponse.TokenPair>> loginWithGoogle(
            @Valid @RequestBody AuthRequest.GoogleLogin request) {
        AuthResponse.TokenPair pair = authService.loginWithGoogle(request);
        return ResponseEntity.ok(ApiResponse.success(pair, "Đăng nhập Google thành công"));
    }

    @DeleteMapping("/me")
    @Operation(summary = "AUTH-1: Tự xóa và ẩn danh hóa tài khoản")
    public ResponseEntity<ApiResponse<Void>> deleteMyAccount(
            @RequestBody(required = false) AuthRequest.DeleteAccount request) {
        Long userId = SecurityUtils.getCurrentUserId();
        authService.deleteMyAccount(userId, request);
        return ResponseEntity.ok(ApiResponse.success(null, "Tài khoản đã được xóa"));
    }

    // ── F9 — leaderboard opt-in ───────────────────────────────────────────

    @GetMapping("/me/leaderboard")
    @Operation(summary = "F9.1: Lấy trạng thái opt-in leaderboard của user hiện tại")
    public ResponseEntity<ApiResponse<LeaderboardMeResponse>> getMyLeaderboard() {
        Long userId = SecurityUtils.getCurrentUserId();
        return ResponseEntity.ok(ApiResponse.success(leaderboardService.getMe(userId)));
    }

    @PatchMapping("/me/leaderboard")
    @Operation(summary = "F9.1: Bật/tắt opt-in leaderboard")
    public ResponseEntity<ApiResponse<LeaderboardMeResponse>> setMyLeaderboardOptIn(
            @Valid @RequestBody LeaderboardOptInRequest request) {
        Long userId = SecurityUtils.getCurrentUserId();
        LeaderboardMeResponse result = leaderboardService.setOptIn(userId, request.getOptIn());
        return ResponseEntity.ok(ApiResponse.success(result,
                request.getOptIn() ? "Đã tham gia bảng xếp hạng" : "Đã ẩn khỏi bảng xếp hạng"));
    }
}
