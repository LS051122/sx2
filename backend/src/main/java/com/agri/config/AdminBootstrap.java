package com.agri.config;

import com.agri.service.IdentityService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final IdentityService identity;
    private final String username;
    private final String password;

    public AdminBootstrap(IdentityService identity, @Value("${app.auth.admin-username}") String username,
                          @Value("${app.auth.admin-password}") String password) {
        this.identity = identity;
        this.username = username;
        this.password = password;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (!password.isEmpty()) {
            identity.bootstrap(username, password);
        }
    }
}
