package io.madden.auth;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.Arrays;

@Component
public class AdminBootstrap implements ApplicationRunner {
    private final AdminAccountRepository admins;
    private final String configuredEmails;
    public AdminBootstrap(AdminAccountRepository admins, @Value("${shop.admin.emails:}") String configuredEmails) {
        this.admins = admins; this.configuredEmails = configuredEmails;
    }
    @Override @Transactional
    public void run(ApplicationArguments args) {
        Arrays.stream(configuredEmails.split(","))
            .map(AdminAccount::normalize).filter(email -> !email.isBlank())
            .forEach(email -> admins.findByEmailIgnoreCase(email).orElseGet(() -> admins.save(new AdminAccount(email, AdminRole.SUPER_ADMIN))));
    }
}
