package com.dawit.payments.service;

import com.dawit.payments.domain.User;
import com.dawit.payments.domain.Wallet;
import com.dawit.payments.repository.UserRepository;
import com.dawit.payments.repository.WalletRepository;
import com.dawit.payments.web.DtoMapper;
import com.dawit.payments.web.dto.AccountResponse;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class WalletService {

    private final UserRepository userRepository;
    private final WalletRepository walletRepository;

    public WalletService(UserRepository userRepository, WalletRepository walletRepository) {
        this.userRepository = userRepository;
        this.walletRepository = walletRepository;
    }

    @Transactional(readOnly = true)
    public AccountResponse getAccount(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BusinessException("USER_NOT_FOUND", "User not found"));
        Wallet wallet = walletRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Wallet not found"));
        return DtoMapper.toAccountResponse(user, wallet);
    }

    @Transactional(readOnly = true)
    public Wallet getWalletForUser(UUID userId) {
        return walletRepository.findByUserId(userId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Wallet not found"));
    }

    @Transactional(readOnly = true)
    public Wallet getWallet(UUID walletId) {
        return walletRepository.findById(walletId)
                .orElseThrow(() -> new BusinessException("WALLET_NOT_FOUND", "Wallet not found"));
    }
}
