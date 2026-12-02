package com.astroluxeon.usccourseplanner.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.astroluxeon.usccourseplanner.dto.auth.LoginRequest;
import com.astroluxeon.usccourseplanner.dto.auth.RegisterRequest;
import com.astroluxeon.usccourseplanner.exception.EmailAlreadyRegisteredException;
import com.astroluxeon.usccourseplanner.exception.InvalidRegistrationException;
import com.astroluxeon.usccourseplanner.model.User;
import com.astroluxeon.usccourseplanner.repository.UserRepository;
import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import com.astroluxeon.usccourseplanner.security.DatabaseUserDetailsService;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Uses the real password encoder and authentication provider; only the database is mocked. */
class AuthServiceTest {

    private UserRepository users;
    private PasswordEncoder encoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        users = mock(UserRepository.class);
        encoder = PasswordEncoderFactories.createDelegatingPasswordEncoder();
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(new DatabaseUserDetailsService(users));
        provider.setPasswordEncoder(encoder);
        authService = new AuthService(users, encoder, new ProviderManager(provider));
        given(users.saveAndFlush(any(User.class))).willAnswer(call -> call.getArgument(0));
    }

    @Test
    void registerStoresNormalizedEmailAndHashedPassword() {
        Authentication result = authService.register(new RegisterRequest("  Trojan@USC.edu ", "fight-on-123"));

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(users).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getEmail()).isEqualTo("trojan@usc.edu");
        assertThat(saved.getValue().getPasswordHash()).startsWith("{bcrypt}").doesNotContain("fight-on-123");
        assertThat(encoder.matches("fight-on-123", saved.getValue().getPasswordHash())).isTrue();

        AuthenticatedUser principal = (AuthenticatedUser) result.getPrincipal();
        assertThat(principal.getId()).isEqualTo(saved.getValue().getId());
        assertThat(principal.getPassword()).isNull();
    }

    @Test
    void registerRefusesTakenEmail() {
        given(users.existsByEmail("trojan@usc.edu")).willReturn(true);

        assertThatThrownBy(() -> authService.register(new RegisterRequest("Trojan@usc.edu", "fight-on-123")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
        verify(users, never()).saveAndFlush(any());
    }

    @Test
    void registerTreatsUniqueConstraintRaceAsTakenEmail() {
        given(users.saveAndFlush(any(User.class))).willThrow(new DataIntegrityViolationException("uq_users_email"));

        assertThatThrownBy(() -> authService.register(new RegisterRequest("trojan@usc.edu", "fight-on-123")))
                .isInstanceOf(EmailAlreadyRegisteredException.class);
    }

    @Test
    void registerRefusesPasswordsLongerThan72Bytes() {
        String longPassword = "é".repeat(40); // 40 characters, 80 bytes in UTF-8
        assertThatThrownBy(() -> authService.register(new RegisterRequest("trojan@usc.edu", longPassword)))
                .isInstanceOf(InvalidRegistrationException.class);
    }

    @Test
    void loginSucceedsWithCorrectPassword() {
        User stored = new User("trojan@usc.edu", encoder.encode("fight-on-123"));
        given(users.findByEmail("trojan@usc.edu")).willReturn(Optional.of(stored));

        Authentication result = authService.login(new LoginRequest("TROJAN@usc.edu", "fight-on-123"));

        AuthenticatedUser principal = (AuthenticatedUser) result.getPrincipal();
        assertThat(principal.getId()).isEqualTo(stored.getId());
        assertThat(principal.getPassword()).as("hash erased after login").isNull();
    }

    @Test
    void loginFailsWithWrongPasswordOrUnknownEmail() {
        User stored = new User("trojan@usc.edu", encoder.encode("fight-on-123"));
        given(users.findByEmail("trojan@usc.edu")).willReturn(Optional.of(stored));
        given(users.findByEmail("nobody@usc.edu")).willReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(new LoginRequest("trojan@usc.edu", "wrong-password")))
                .isInstanceOf(BadCredentialsException.class);
        assertThatThrownBy(() -> authService.login(new LoginRequest("nobody@usc.edu", "fight-on-123")))
                .isInstanceOf(BadCredentialsException.class);
    }
}
