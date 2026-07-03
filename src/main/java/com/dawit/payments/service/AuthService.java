package com.dawit.payments.service;

import com.dawit.payments.domain.User;
import com.dawit.payments.domain.UserRole;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.repository.UserRepository;
import com.dawit.payments.repository.WalletRepository;
import com.dawit.payments.security.AuthenticatedUser;
import com.dawit.payments.security.JwtService;
import com.dawit.payments.web.DtoMapper;
import com.dawit.payments.web.dto.AuthResponse;
import com.dawit.payments.web.dto.LoginRequest;
import com.dawit.payments.web.dto.RegisterRequest;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthenticationManager authenticationManager;
    private final AuditService auditService;

    public AuthService(
            UserRepository userRepository,
            WalletRepository walletRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            AuthenticationManager authenticationManager,
            AuditService auditService) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.authenticationManager = authenticationManager;
        this.auditService = auditService;
    }

    @Transactional
    public AuthResponse register(RegisterRequest request) {
        if (userRepository.existsByEmail(request.email())) {
            throw new BusinessException("EMAIL_ALREADY_EXISTS", "Email is already registered");
        }
        Instant now = Instant.now();
        User user = new User(
                UUID.randomUUID(),
                request.email(),
                passwordEncoder.encode(request.password()),
                UserRole.USER,
                now);
        userRepository.save(user);

        Wallet wallet = new Wallet(UUID.randomUUID(), user.getId(), 0L, "USD", now);
        walletRepository.save(wallet);

        auditService.record(user.getId(), "USER_REGISTERED", "user", user.getId(), Map.of("email", user.getEmail()));

        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole().name());
        return new AuthResponse(token, "Bearer", DtoMapper.toUserResponse(user));
    }

    public AuthResponse login(LoginRequest request) {
        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(request.email(), request.password()));
        } catch (AuthenticationException ex) {
            throw new BusinessException("INVALID_CREDENTIALS", "Invalid email or password");
        }

        User user = userRepository.findByEmail(request.email())
                .orElseThrow(() -> new BusinessException("INVALID_CREDENTIALS", "Invalid email or password"));

        auditService.record(user.getId(), "USER_LOGIN", "user", user.getId(), Map.of());

        String token = jwtService.generateToken(user.getId(), user.getEmail(), user.getRole().name());
        return new AuthResponse(token, "Bearer", DtoMapper.toUserResponse(user));
    }

    public AuthenticatedUser requireUser(AuthenticatedUser principal) {
        if (principal == null) {
            throw new BusinessException("UNAUTHORIZED", "Authentication required");
        }
        return principal;
    }
}
