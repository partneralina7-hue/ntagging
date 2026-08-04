package com.ntagging.security;

import com.ntagging.security.dto.AdminSessionResponse;
import com.ntagging.security.dto.LoginRequest;
import com.ntagging.security.dto.PasswordChangeRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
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

    private final AdminUserDetailsService adminUserDetailsService;
    private final AdminUserRepository adminUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;
    private final SecurityContextRepository securityContextRepository;
    private final SessionAuthenticationStrategy sessionAuthenticationStrategy;
    private final String missingUserPasswordHash;
    private final SecurityContextLogoutHandler contextLogoutHandler = new SecurityContextLogoutHandler();
    private final CookieClearingLogoutHandler cookieLogoutHandler = new CookieClearingLogoutHandler("JSESSIONID");

    public AdminAuthenticationService(
            AdminUserDetailsService adminUserDetailsService,
            AdminUserRepository adminUserRepository,
            PasswordEncoder passwordEncoder,
            LoginAttemptService loginAttemptService,
            SecurityContextRepository securityContextRepository,
            SessionAuthenticationStrategy sessionAuthenticationStrategy) {
        this.adminUserDetailsService = adminUserDetailsService;
        this.adminUserRepository = adminUserRepository;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
        this.securityContextRepository = securityContextRepository;
        this.sessionAuthenticationStrategy = sessionAuthenticationStrategy;
        // 不存在账号也走一次相同 BCrypt 成本，避免通过明显时序差异枚举用户名。
        this.missingUserPasswordHash = passwordEncoder.encode("ntagging-missing-admin-placeholder");
    }

    public AdminSessionResponse login(
            LoginRequest loginRequest, HttpServletRequest request, HttpServletResponse response) {
        String username = normalizeUsername(loginRequest == null ? null : loginRequest.getUsername());
        String password = loginRequest == null || loginRequest.getPassword() == null ? "" : loginRequest.getPassword();
        String remoteAddress = request.getRemoteAddr();
        return loginAttemptService.withKeyLock(username, remoteAddress,
                () -> loginWithinKeyLock(username, password, remoteAddress, request, response));
    }

    private AdminSessionResponse loginWithinKeyLock(
            String username,
            String password,
            String remoteAddress,
            HttpServletRequest request,
            HttpServletResponse response) {
        if (loginAttemptService.isBlocked(username, remoteAddress)) {
            throw new LoginRateLimitedException();
        }

        UserDetails userDetails;
        boolean accountExists = true;
        try {
            userDetails = adminUserDetailsService.loadUserByUsername(username);
        } catch (UsernameNotFoundException exception) {
            accountExists = false;
            userDetails = null;
        }

        // 密码匹配必须先于 enabled 判断，停用、不存在与密码错误走等价 BCrypt 路径。
        String passwordHash = accountExists ? userDetails.getPassword() : missingUserPasswordHash;
        boolean passwordMatches = passwordEncoder.matches(password, passwordHash);
        if (!accountExists || !userDetails.isEnabled() || !passwordMatches) {
            loginAttemptService.recordFailure(username, remoteAddress);
            throw new InvalidCredentialsException();
        }

        Authentication authentication = UsernamePasswordAuthenticationToken.authenticated(
                userDetails.getUsername(), null, userDetails.getAuthorities());
        loginAttemptService.clear(username, remoteAddress);

        try {
            // 控制器式 JSON 登录同样必须先迁移既有 Session，再保存已认证上下文。
            sessionAuthenticationStrategy.onAuthentication(authentication, request, response);
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);
            securityContextRepository.saveContext(context, request, response);
            return currentAdmin(authentication);
        } catch (AuthenticationException exception) {
            // 会话策略拒绝时不保留半完成认证上下文，也不把系统问题伪装成成功登录。
            SecurityContextHolder.clearContext();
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
