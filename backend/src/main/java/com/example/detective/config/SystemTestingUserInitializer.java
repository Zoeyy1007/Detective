package com.example.detective.config;

import com.example.detective.model.UserAccount;
import com.example.detective.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class SystemTestingUserInitializer implements ApplicationRunner {
    public static final String SYSTEM_EMAIL = "system.testing@detective.local";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String password;

    public SystemTestingUserInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${app.auth.system-testing-password:}") String password
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.password = password;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (password == null || password.isBlank()) return;
        UserAccount user = userRepository.findByEmailIgnoreCase(SYSTEM_EMAIL)
                .orElseThrow(() -> new IllegalStateException("The system testing user was not migrated."));
        user.activateCreatorLogin(passwordEncoder.encode(password));
    }
}
