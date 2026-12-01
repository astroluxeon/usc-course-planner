package com.astroluxeon.usccourseplanner.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class CurrentUserServiceTest {

    private static final UUID ME = UUID.randomUUID();
    private static final UUID SOMEONE_ELSE = UUID.randomUUID();

    private final CurrentUserService currentUser = new CurrentUserService();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static void logInAs(UUID id) {
        AuthenticatedUser user = new AuthenticatedUser(id, "trojan@usc.edu", null);
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(user, null, user.getAuthorities()));
    }

    @Test
    void returnsLoggedInUserId() {
        logInAs(ME);
        assertThat(currentUser.requireUserId()).isEqualTo(ME);
    }

    @Test
    void ownerCanAccessOwnData() {
        logInAs(ME);
        currentUser.requireOwner(ME);
    }

    @Test
    void anotherUsersDataIsRefused() {
        logInAs(ME);
        assertThatThrownBy(() -> currentUser.requireOwner(SOMEONE_ELSE))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> currentUser.requireOwner(null))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void notLoggedInIsRefused() {
        assertThat(currentUser.currentUser()).isEmpty();
        assertThatThrownBy(currentUser::requireUserId)
                .isInstanceOf(AuthenticationCredentialsNotFoundException.class);
    }
}
