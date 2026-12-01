package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.dto.auth.LoginRequest;
import com.astroluxeon.usccourseplanner.dto.auth.RegisterRequest;
import com.astroluxeon.usccourseplanner.exception.EmailAlreadyRegisteredException;
import com.astroluxeon.usccourseplanner.exception.InvalidRegistrationException;
import com.astroluxeon.usccourseplanner.model.User;
import com.astroluxeon.usccourseplanner.repository.UserRepository;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.security.EmailNormalizer;
import java.nio.charset.StandardCharsets;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates accounts and checks credentials. Establishing the session is done by {@code SessionLogin}. */
@Service
public class AuthService {

    /** BCrypt only reads the first 72 bytes of a password; longer ones are refused rather than truncated. */
    static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;

    public AuthService(UserRepository userRepository,
                       PasswordEncoder passwordEncoder,
                       AuthenticationManager authenticationManager) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
    }

    @Transactional
    public Authentication register(RegisterRequest request) {
        String email = EmailNormalizer.normalize(request.email());
        if (exceedsBcryptLimit(request.password())) {
            throw new InvalidRegistrationException("Password must be at most 72 bytes.");
        }
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyRegisteredException();
        }

        User user;
        try {
            user = userRepository.saveAndFlush(new User(email, passwordEncoder.encode(request.password())));
        } catch (DataIntegrityViolationException e) {
            // Another request registered the same email between the check and the insert.
            throw new EmailAlreadyRegisteredException();
        }

        AuthenticatedUser principal = AuthenticatedUser.from(user);
        principal.eraseCredentials();
        return UsernamePasswordAuthenticationToken.authenticated(principal, null, principal.getAuthorities());
    }

    /** @throws org.springframework.security.core.AuthenticationException if the email or password is wrong */
    public Authentication login(LoginRequest request) {
        if (exceedsBcryptLimit(request.password())) {
            throw new BadCredentialsException("Invalid email or password.");
        }
        return authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                EmailNormalizer.normalize(request.email()), request.password()));
    }

    private static boolean exceedsBcryptLimit(String password) {
        return password.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES;
    }
}
