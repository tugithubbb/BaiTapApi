package com.example.demo.services;

import com.example.demo.Entity.LoginHistory;
import com.example.demo.Entity.User;
import com.example.demo.dto.request.LoginRequest;
import com.example.demo.dto.response.AuthResponse;
import com.example.demo.dto.response.LoginResponse;
import com.example.demo.exception.AppException;
import com.example.demo.exception.ErrorCode;
import com.example.demo.repository.LoginHistoryRepository;
import com.example.demo.repository.UserRepository;
import com.nimbusds.jose.*;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.experimental.NonFinal;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
@FieldDefaults(level = AccessLevel.PRIVATE, makeFinal = true)
public class AuthenticationService {
    UserRepository userRepository;
    PasswordEncoder passwordEncoder;
    LoginHistoryRepository loginHistoryRepository;

    @NonFinal
    @Value("${jwt.signerKey}")
    protected String SIGNER_KEY;

    @NonFinal
    @Value("${jwt.valid-duration}")
    protected long VALID_DURATION;

    @NonFinal
    @Value("${jwt.refreshable-duration}")
    protected long REFRESHABLE_DURATION;
    public LoginResponse login(LoginRequest request, HttpServletRequest httpServletRequest) {
        User user = userRepository.findByUsername(request.getUsername())
                .orElseThrow(() -> new AppException(ErrorCode.USER_NOT_EXISTED));

        if (!passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            throw new AppException(ErrorCode.UNAUTHENTICATED);
        }
        saveLoginHistory(user,httpServletRequest);

        AuthResponse access = generateAccessToken(user);
        AuthResponse refresh = generateRefreshToken(user);

        return LoginResponse.builder()
                .accessToken(access.getToken())
                .refreshToken(refresh.getToken())
                .expiryTime(access.getExpiryTime())
                .build();
    }
    private void saveLoginHistory(User user, HttpServletRequest request) {
        LoginHistory loginHistory = LoginHistory.builder()
                .user(user)
                .loginTime(LocalDateTime.now())
                .ipAddress(getClientIp(request))
                .deviceInfo(request.getHeader("User-Agent"))
                .build();
        loginHistoryRepository.save(loginHistory);
    }
    private String getClientIp(HttpServletRequest request) {
        String ip = request.getHeader("X-Forwarded-For");
        if (ip == null || ip.isEmpty()) {
            ip = request.getRemoteAddr();
        }
        return ip;
    }

    public AuthResponse generateAccessToken(User user) {
        return generateToken(user, VALID_DURATION);
    }

    public AuthResponse generateRefreshToken(User user) {
        return generateToken(user, REFRESHABLE_DURATION);
    }

    private AuthResponse generateToken(User user, long durationSeconds) {
        Date expiryDate = Date.from(Instant.now().plus(durationSeconds, ChronoUnit.SECONDS));
        JWTClaimsSet claims = new JWTClaimsSet.Builder()
                .subject(user.getId().toString())
                .issuer("devteria.com")
                .issueTime(new Date())
                .expirationTime(expiryDate)
                .jwtID(UUID.randomUUID().toString())
                .claim("scope", "USER")
                .build();
        try {
            JWSObject jws = new JWSObject(new JWSHeader(JWSAlgorithm.HS512),
                    new Payload(claims.toJSONObject()));
            jws.sign(new MACSigner(SIGNER_KEY.getBytes()));
            return new AuthResponse(jws.serialize(), expiryDate.getTime());
        } catch (JOSEException e) {
            throw new RuntimeException(e);
        }
    }
}