package com.spendwise.config;

import com.spendwise.model.AppUser;
import com.spendwise.repository.UserRepository;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
@Profile("local")
public class LocalDemoAccount {
    @Bean
    ApplicationRunner createDemo(UserRepository users, PasswordEncoder encoder) {
        return args -> {
            if (users.findByEmail("admin@spendwise.com").isEmpty())
                users.save(new AppUser("SpendWise Demo", "admin@spendwise.com", encoder.encode("SpendWise@123")));
        };
    }
}
