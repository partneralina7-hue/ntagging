package com.ntagging.security;

import com.ntagging.security.dto.AdminSessionResponse;
import com.ntagging.security.dto.CsrfResponse;
import com.ntagging.security.dto.ErrorResponse;
import com.ntagging.security.dto.LoginRequest;
import com.ntagging.security.dto.PasswordChangeRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 管理后台的 Session 认证 HTTP 契约。 */
@RestController
@RequestMapping("/api/admin/auth")
public class AuthController {

    private static final ErrorResponse INVALID_CREDENTIALS =
            new ErrorResponse("Invalid username or password.");

    private final AdminAuthenticationService authenticationService;

    public AuthController(AdminAuthenticationService authenticationService) {
        this.authenticationService = authenticationService;
    }

    @GetMapping("/csrf")
    public CsrfResponse csrf(CsrfToken csrfToken) {
        // 读取延迟 Token 会触发 CookieCsrfTokenRepository 写入可由前端读取的 XSRF-TOKEN。
        return new CsrfResponse(csrfToken.getHeaderName(), csrfToken.getToken());
    }

    @PostMapping("/login")
    public ResponseEntity<?> login(
            @RequestBody(required = false) LoginRequest loginRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        try {
            return ResponseEntity.ok(authenticationService.login(loginRequest, request, response));
        } catch (AdminAuthenticationService.LoginRateLimitedException exception) {
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(INVALID_CREDENTIALS);
        } catch (AdminAuthenticationService.InvalidCredentialsException exception) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(INVALID_CREDENTIALS);
        }
    }

    @GetMapping("/session")
    public AdminSessionResponse session(Authentication authentication) {
        return authenticationService.currentAdmin(authentication);
    }

    @PutMapping("/password")
    public ResponseEntity<?> changePassword(
            Authentication authentication,
            @RequestBody(required = false) PasswordChangeRequest passwordRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        try {
            authenticationService.changePassword(authentication, passwordRequest, request, response);
            return ResponseEntity.noContent().build();
        } catch (AdminAuthenticationService.InvalidCurrentPasswordException exception) {
            return ResponseEntity.badRequest().body(new ErrorResponse("Current password is incorrect."));
        } catch (AdminAuthenticationService.InvalidNewPasswordException exception) {
            return ResponseEntity.badRequest().body(new ErrorResponse("New password does not meet requirements."));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        authenticationService.logout(authentication, request, response);
        return ResponseEntity.noContent().build();
    }
}
