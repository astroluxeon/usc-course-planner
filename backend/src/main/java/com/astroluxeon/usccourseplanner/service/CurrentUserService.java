package com.astroluxeon.usccourseplanner.service;

import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import java.util.Optional;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationCredentialsNotFoundException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/**
 * Who is making the current request. Use this in controllers and services instead of trusting a
 * user id sent by the client:
 *
 * <pre>
 *   UUID userId = currentUserService.requireUserId();          // 401 if not logged in
 *   preferencesRepository.findByUserId(userId);                 // scope queries to the owner
 *   currentUserService.requireOwner(plan.getUserId());          // 403 if the row belongs to someone else
 * </pre>
 */
@Service
public class CurrentUserService {

    public Optional<AuthenticatedUser> currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null
                && authentication.isAuthenticated()
                && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return Optional.of(user);
        }
        return Optional.empty();
    }

    /** @throws AuthenticationCredentialsNotFoundException (answered as 401) if nobody is logged in */
    public AuthenticatedUser requireUser() {
        return currentUser().orElseThrow(
                () -> new AuthenticationCredentialsNotFoundException("Please log in to continue."));
    }

    public UUID requireUserId() {
        return requireUser().getId();
    }

    /** @throws AccessDeniedException (answered as 403) if the resource belongs to another account */
    public void requireOwner(UUID ownerId) {
        if (ownerId == null || !ownerId.equals(requireUserId())) {
            throw new AccessDeniedException("You do not have access to this resource.");
        }
    }
}
