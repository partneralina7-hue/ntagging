package com.ntagging.security;

import com.ntagging.security.dto.AdminSessionResponse;
import com.ntagging.security.dto.LoginRequest;
import com.ntagging.security.dto.PasswordChangeRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.authentication.logout.CookieClearingLogoutHandler;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.authentication.session.SessionAuthenticationStrategy;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

/** 管理员登录、会话建立、改密和退出的唯一业务入口。 */
@Service
public class AdminAuthenticationService {

    private final AuthenticationManager authenticationManager;
    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final SecurityContextLogoutHandler contextLogoutHandler = new SecurityContextLogoutHandler();
    private final CookieClearingLogoutHandler cookieLogoutHandler = new CookieClearingLogoutHandler("JSESSIONID");

    public AdminAuthenticationService(
            AuthenticationManager authenticationManager,
            AdminUserRepository adminUserRepository,
            PasswordEncoder passwordEncoder,
            LoginAttemptService loginAttemptService,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy) {
        this.authenticationManager = authenticationManager;
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
    }

    public AdminSessionResponse login(
            LoginRequest loginRequest, HttpServletRequest request, HttpServletResponse response) {
        String username = normalizeUsername(loginRequest == null ? null : loginRequest.getUsername());
        String password = loginRequest == null || loginRequest.getPassword() == null ? "" : loginRequest.getPassword();
        String remoteAddress = request.getRemoteAddr();
        if (loginAttemptService.isBlocked(username, remoteAddress)) {
            throw new LoginRateLimitedException();
        }

        try {
            Authentication authentication = authenticationManager.authenticate(
                    UsernamePasswordAuthenticationToken.unauthenticated(username, password));
            loginAttemptService.clear(username, remoteAddress);

            // 控制器式 JSON 登录同样必须先迁移既有 Session，再保存已认证上下文。
            sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, request, response);
            return currentAdmin(authentication);
        } catch (AuthenticationException exception) {
            loginAttemptService.recordFailure(username, remoteAddress);
            throw new InvalidCredentialsException();
        }
    }

    @Transactional(readOnly = true)
    public AdminSessionResponse currentAdmin(Authentication authentication) {
        AdminUser admin = requireCurrentAdmin(authentication);
        return new AdminSessionResponse(Long.toString(admin.getId()), admin.getUsername());
    }

    @Transactional
    public void changePassword(
            Authentication authentication,
            PasswordChangeRequest passwordRequest,
            HttpServletRequest request,
            HttpServletResponse response) {
        AdminUser admin = requireCurrentAdmin(authentication);
        String currentPassword = passwordRequest == null ? null : passwordRequest.getCurrentPassword();
        String newPassword = passwordRequest == null ? null : passwordRequest.getNewPassword();
        if (currentPassword == null || !passwordEncoder.matches(currentPassword, admin.getPasswordHash())) {
            throw new InvalidCurrentPasswordException();
        }
        if (!isStrongPassword(newPassword) || passwordEncoder.matches(newPassword, admin.getPasswordHash())) {
            throw new InvalidNewPasswordException();
        }

        admin.changePasswordHash(passwordEncoder.encode(newPassword));
        adminUserRepository.saveAndFlush(admin);
        logout(authentication, request, response);
    }

    public void logout(Authentication authentication, HttpServletRequest request, HttpServletResponse response) {
        // 先清除上下文并失效服务器 Session，再明确下发删除认证 Cookie 的响应。
        contextLogoutHandler.logout(request, response, authentication);
        cookieLogoutHandler.logout(request, response, authentication);
    }

    private AdminUser requireCurrentAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new InvalidCredentialsException();
        }
        return adminUserRepository.findByUsername(authentication.getName())
                .orElseThrow(InvalidCredentialsException::new);
    }

    private String normalizeUsername(String username) {
        return username == null ? "" : username.trim().toLowerCase(Locale.ROOT);
    }

    private boolean isStrongPassword(String password) {
        if (password == null || password.length() < 12 || password.length() > 72) {
            return false;
        }
        boolean uppercase = false;
        boolean lowercase = false;
        boolean digit = false;
        boolean special = false;
        for (int index = 0; index < password.length(); index++) {
            char character = password.charAt(index);
            uppercase |= Character.isUpperCase(character);
            lowercase |= Character.isLowerCase(character);
            digit |= Character.isDigit(character);
            special |= !Character.isLetterOrDigit(character);
        }
        return uppercase && lowercase && digit && special;
    }

    public static final class InvalidCredentialsException extends RuntimeException {
    }

    public static final class LoginRateLimitedException extends RuntimeException {
    }

    public static final class InvalidCurrentPasswordException extends RuntimeException {
    }

    public static final class InvalidNewPasswordException extends RuntimeException {
    }
}
