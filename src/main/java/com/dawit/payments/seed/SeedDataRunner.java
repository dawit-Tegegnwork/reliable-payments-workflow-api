package com.dawit.payments.seed;

import com.dawit.payments.config.AppProperties;
import com.dawit.payments.domain.User;
import com.dawit.payments.domain.UserRole;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.repository.UserRepository;
import com.dawit.payments.repository.WalletRepository;
import com.dawit.payments.service.TransactionService;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class SeedDataRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(SeedDataRunner.class);

    private final AppProperties appProperties;
    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final TransactionService transactionService;

    public SeedDataRunner(
            AppProperties appProperties,
            UserRepository userRepository,
            WalletRepository walletRepository,
            PasswordEncoder passwordEncoder,
            TransactionService transactionService) {
        this.appProperties = appProperties;
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.passwordEncoder = passwordEncoder;
        this.transactionService = transactionService;
    }

    @Override
    public void run(String... args) {
        if (!appProperties.seed().enabled()) {
            return;
        }
        if (userRepository.count() > 0) {
            return;
        }

        log.info("Seeding demo users and transactions");

        Instant now = Instant.now();
        User admin = createUser("admin@demo.local", UserRole.ADMIN, now);
        User alice = createUser("alice@demo.local", UserRole.USER, now);
        User bob = createUser("bob@demo.local", UserRole.USER, now);

        Wallet adminWallet = createWallet(admin.getId(), now);
        Wallet aliceWallet = createWallet(alice.getId(), now);
        Wallet bobWallet = createWallet(bob.getId(), now);

        transactionService.deposit(admin.getId(), aliceWallet.getId(), 200_000L, "seed-deposit-alice");
        transactionService.transfer(
                alice.getId(),
                aliceWallet.getId(),
                bobWallet.getId(),
                75_000L,
                "seed-transfer-alice-bob");
        transactionService.withdraw(bob.getId(), bobWallet.getId(), 60_000L, "seed-withdraw-bob-pending");

        log.info("Seed complete. Demo credentials: admin@demo.local / ChangeMe123!");
    }

    private User createUser(String email, UserRole role, Instant now) {
        User user = new User(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode("ChangeMe123!"),
                role,
                now);
        return userRepository.save(user);
    }

    private Wallet createWallet(UUID userId, Instant now) {
        Wallet wallet = new Wallet(UUID.randomUUID(), userId, 0L, "USD", now);
        return walletRepository.save(wallet);
    }
}
