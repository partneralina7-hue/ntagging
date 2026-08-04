package com.ntagging.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/** 只在部署环境显式提供成对变量时触发一次性管理员初始化，不提供任何网络管理入口。 */
@Component
public class AdminBootstrapRunner implements ApplicationRunner {

    private final AdminBootstrapService bootstrapService;
    private final String username;
    private final String password;

    public AdminBootstrapRunner(
            AdminBootstrapService bootstrapService,
            @Value("${ADMIN_BOOTSTRAP_USERNAME:}") String username,
            @Value("${ADMIN_BOOTSTRAP_PASSWORD:}") String password) {
        this.bootstrapService = bootstrapService;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        boolean usernamePresent = username != null && !username.isBlank();
        boolean passwordPresent = password != null && !password.isBlank();
        if (!usernamePresent && !passwordPresent) {
            return;
        }
        if (usernamePresent != passwordPresent) {
            throw new IllegalStateException(
                    "ADMIN_BOOTSTRAP_USERNAME and ADMIN_BOOTSTRAP_PASSWORD must both be configured or both be absent.");
        }
        bootstrapService.bootstrap(username, password);
    }
}
