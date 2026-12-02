package com.astroluxeon.usccourseplanner.dto.auth;

import com.astroluxeon.usccourseplanner.security.AuthenticatedUser;
import java.util.UUID;

/** The account fields the frontend may see. Never includes the password hash. */
public record UserResponse(UUID id, String email) {

    public static UserResponse from(AuthenticatedUser user) {
        return new UserResponse(user.getId(), user.getEmail());
    }
}
