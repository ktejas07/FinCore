package com.fincore.auth;

import com.fincore.customer.Customer;
import com.fincore.otp.SandboxNotificationResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * REST controller exposing all authentication, session, email-verification, and password endpoints
 * under {@code /api/auth}.
 *
 * <p><b>Previous Flow:</b> Invoked by {@code frontend/src/api/authApi.js} (e.g., {@code loginCustomer},
 * {@code sendLoginOtp}, {@code verifyLoginOtp}, {@code restoreSession}, {@code logoutCustomer},
 * {@code logoutAllDevices}, {@code verifyRegistration}, {@code resendVerification},
 * {@code forgotPassword}, {@code resetPassword}, {@code changePassword}, and
 * {@code fetchAuthSandboxInbox}). Requests pass through {@code CorrelationIdFilter},
 * {@code SecurityConfig} (public {@code permitAll} routes vs. JWT-protected routes), and
 * {@code LoginRateLimitInterceptor} (registered in {@code WebConfig} for brute-force-sensitive paths).</p>
 *
 * <p><b>Current Responsibility:</b> Validates request DTOs ({@code @Valid}), captures client IP and
 * {@code User-Agent}, delegates business logic to {@code AuthService}, mints short-lived JWT access
 * tokens via {@code JwtService}, and manages long-lived opaque refresh tokens via
 * {@code RefreshTokenService} stored in an {@code HttpOnly}, {@code SameSite=Strict} cookie scoped to
 * {@code /api/auth} (protecting the refresh token from JavaScript XSS reads and cross-site requests).</p>
 *
 * <p><b>Next Flow:</b> Returns {@link TokenLoginResponse}, {@link OtpDispatchResponse},
 * {@link MessageResponse}, or sandbox inbox JSON (HTTP 200/404), plus {@code Set-Cookie} headers for
 * {@value #REFRESH_COOKIE_NAME}. Thrown auth exceptions are converted to structured 401/400/429 JSON by
 * {@code GlobalExceptionHandler}.</p>
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    /** Cookie name carrying the raw opaque refresh token (sent only to {@code /api/auth/*}). */
    public static final String REFRESH_COOKIE_NAME = "fincore_refresh";

    private final AuthService authService;
    private final JwtService jwtService;
    private final RefreshTokenService refreshTokenService;
    private final boolean secureCookie;
    private final boolean sandboxInboxEnabled;

    public AuthController(
            AuthService authService,
            JwtService jwtService,
            RefreshTokenService refreshTokenService,
            @Value("${fincore.cookie.secure:false}") boolean secureCookie,
            @Value("${fincore.sandbox.inbox-enabled:false}") boolean sandboxInboxEnabled) {

        this.authService = authService;
        this.jwtService = jwtService;
        this.refreshTokenService = refreshTokenService;
        this.secureCookie = secureCookie;
        this.sandboxInboxEnabled = sandboxInboxEnabled;
    }

    /**
     * Handles {@code POST /api/auth/login} (from {@code authApi.loginCustomer}).
     * Authenticates email + password via {@code AuthService}, issues a JWT access token and a new
     * refresh-token family, and stores the refresh token in an {@code HttpOnly} cookie.
     */
    @PostMapping("/login")
    @ResponseStatus(HttpStatus.OK)
    public TokenLoginResponse login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        String ip = httpRequest.getRemoteAddr();
        String userAgent = httpRequest.getHeader("User-Agent");

        Customer customer = authService.authenticate(
                request.email(),
                request.password(),
                ip,
                userAgent
        );

        String accessToken = jwtService.generateAccessToken(customer);
        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueToken(customer.getCustomerId(), ip, userAgent);

        writeRefreshCookie(httpResponse, refresh.rawToken(), refreshTokenService.getRefreshTokenMaxAgeSeconds());

        return new TokenLoginResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirySeconds(),
                customer.getCustomerId(),
                customer.getFullName(),
                customer.getEmail(),
                "Login successful"
        );
    }

    /**
     * Handles {@code POST /api/auth/login/otp/send} (from {@code authApi.sendLoginOtp}).
     * Rate-limited strictly (6 req/min/IP) in {@code LoginRateLimitInterceptor}.
     */
    @PostMapping("/login/otp/send")
    @ResponseStatus(HttpStatus.OK)
    public OtpDispatchResponse sendLoginOtp(@Valid @RequestBody OtpLoginSendRequest request) {
        return authService.sendLoginOtp(request.identifier());
    }

    /**
     * Handles {@code POST /api/auth/login/otp/verify} (from {@code authApi.verifyLoginOtp}).
     * Verifies the 6-digit login OTP and issues the same JWT + refresh-cookie session as password login.
     */
    @PostMapping("/login/otp/verify")
    @ResponseStatus(HttpStatus.OK)
    public TokenLoginResponse verifyLoginOtp(
            @Valid @RequestBody OtpLoginVerifyRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        String ip = httpRequest.getRemoteAddr();
        String userAgent = httpRequest.getHeader("User-Agent");

        Customer customer = authService.authenticateWithOtp(
                request.identifier(),
                request.otpId(),
                request.otpCode(),
                ip,
                userAgent
        );

        String accessToken = jwtService.generateAccessToken(customer);
        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueToken(customer.getCustomerId(), ip, userAgent);

        writeRefreshCookie(httpResponse, refresh.rawToken(), refreshTokenService.getRefreshTokenMaxAgeSeconds());

        return new TokenLoginResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirySeconds(),
                customer.getCustomerId(),
                customer.getFullName(),
                customer.getEmail(),
                "OTP login successful"
        );
    }

    /**
     * Handles {@code POST /api/auth/refresh} (from {@code authApi.restoreSession} and 401 retry in
     * {@code authorizedFetch}). Rotates the refresh cookie via {@code RefreshTokenService} (with reuse
     * detection), re-checks that the customer is still active, and returns a fresh JWT access token.
     */
    @PostMapping("/refresh")
    @ResponseStatus(HttpStatus.OK)
    public TokenLoginResponse refresh(
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String refreshToken,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse) {

        String ip = httpRequest.getRemoteAddr();
        String userAgent = httpRequest.getHeader("User-Agent");

        RefreshTokenService.RotatedRefreshToken rotated =
                refreshTokenService.rotateToken(refreshToken, ip, userAgent);

        Customer customer = authService.getActiveCustomer(rotated.customerId());
        String accessToken = jwtService.generateAccessToken(customer);

        writeRefreshCookie(httpResponse, rotated.rawToken(), refreshTokenService.getRefreshTokenMaxAgeSeconds());

        return new TokenLoginResponse(
                accessToken,
                "Bearer",
                jwtService.getAccessTokenExpirySeconds(),
                customer.getCustomerId(),
                customer.getFullName(),
                customer.getEmail(),
                "Token refreshed"
        );
    }

    /**
     * Handles {@code POST /api/auth/logout} (from {@code authApi.logoutCustomer}).
     * Revokes the current refresh token in the DB (if present) and expires the browser cookie.
     */
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.OK)
    public MessageResponse logout(
            @CookieValue(name = REFRESH_COOKIE_NAME, required = false) String refreshToken,
            HttpServletResponse httpResponse) {

        refreshTokenService.revokeToken(refreshToken);
        clearRefreshCookie(httpResponse);
        return new MessageResponse("Logged out successfully");
    }

    /**
     * Handles {@code POST /api/auth/logout-all} (from {@code authApi.logoutAllDevices}).
     * Requires a valid CUSTOMER JWT; revokes every active refresh token across all devices and clears
     * the current browser's refresh cookie.
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/logout-all")
    @ResponseStatus(HttpStatus.OK)
    public MessageResponse logoutAll(
            @AuthenticationPrincipal Jwt jwt,
            HttpServletResponse httpResponse) {

        refreshTokenService.revokeAllForCustomer(Long.valueOf(jwt.getSubject()));
        clearRefreshCookie(httpResponse);
        return new MessageResponse("Signed out from all devices");
    }

    /**
     * Handles {@code POST /api/auth/verify-registration} (from {@code authApi.verifyRegistration}).
     * Consumes the registration OTP and activates the customer account.
     */
    @PostMapping("/verify-registration")
    @ResponseStatus(HttpStatus.OK)
    public MessageResponse verifyRegistration(@Valid @RequestBody VerifyRegistrationRequest request) {
        authService.verifyRegistrationEmail(request.email(), request.otpId(), request.otpCode());
        return new MessageResponse("Email verified successfully. You can now sign in.");
    }

    /**
     * Handles {@code POST /api/auth/resend-verification} (from {@code authApi.resendVerification}).
     * Rate-limited strictly (6 req/min/IP) to prevent OTP/email flooding.
     */
    @PostMapping("/resend-verification")
    @ResponseStatus(HttpStatus.OK)
    public OtpDispatchResponse resendVerification(@Valid @RequestBody EmailRequest request) {
        return authService.resendRegistrationVerification(request.email());
    }

    /**
     * Handles {@code POST /api/auth/forgot-password} (from {@code authApi.forgotPassword}).
     * Rate-limited strictly (6 req/min/IP); delegates to {@code AuthService} with enumeration-safe copy.
     */
    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.OK)
    public OtpDispatchResponse forgotPassword(@Valid @RequestBody EmailRequest request) {
        return authService.initiatePasswordReset(request.email());
    }

    /**
     * Handles {@code POST /api/auth/reset-password} (from {@code authApi.resetPassword}).
     * Verifies the reset OTP, hashes the new password, unlocks the account, and revokes all sessions.
     */
    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.OK)
    public MessageResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        authService.resetPassword(
                request.email(),
                request.otpId(),
                request.otpCode(),
                request.newPassword()
        );
        return new MessageResponse("Password reset successful. Please sign in with your new password.");
    }

    /**
     * Handles {@code POST /api/auth/change-password} (from {@code authApi.changePassword}).
     * Requires a valid CUSTOMER JWT; verifies the current password, updates the hash, revokes all
     * refresh tokens, and clears the current cookie so the user must sign in again.
     */
    @PreAuthorize("hasRole('CUSTOMER')")
    @PostMapping("/change-password")
    @ResponseStatus(HttpStatus.OK)
    public MessageResponse changePassword(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody ChangePasswordRequest request,
            HttpServletResponse httpResponse) {

        authService.changePassword(
                Long.valueOf(jwt.getSubject()),
                request.currentPassword(),
                request.newPassword()
        );
        clearRefreshCookie(httpResponse);
        return new MessageResponse("Password updated successfully. Please sign in again.");
    }

    /**
     * Handles {@code GET /api/auth/sandbox-inbox} (from {@code authApi.fetchAuthSandboxInbox}).
     * Returns HTTP 404 when {@code fincore.sandbox.inbox-enabled} is {@code false} so the simulated
     * pre-login OTP inbox can be safely disabled outside local/demo environments.
     */
    @GetMapping("/sandbox-inbox")
    public ResponseEntity<List<SandboxNotificationResponse>> getPreLoginSandboxInbox(
            @RequestParam("email") String email) {

        if (!sandboxInboxEnabled) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(authService.getSandboxInboxByEmail(email));
    }

    /**
     * Writes the refresh token as an {@code HttpOnly}, {@code SameSite=Strict} cookie scoped to
     * {@code /api/auth} so JS cannot read it and browsers only send it to auth endpoints.
     */
    private void writeRefreshCookie(HttpServletResponse response, String token, long maxAgeSeconds) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, token)
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(maxAgeSeconds)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    /** Overwrites the refresh cookie with {@code maxAge=0} to instruct the browser to delete it. */
    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(secureCookie)
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }
}
