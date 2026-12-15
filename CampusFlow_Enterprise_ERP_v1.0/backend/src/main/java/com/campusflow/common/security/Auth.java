package com.campusflow.common.security;

import com.campusflow.common.web.ApiException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Optional;

/** Static accessor for the authenticated principal. */
public final class Auth {
    private Auth() {}

    public static Optional<CurrentUser> optional() {
        Authentication a = SecurityContextHolder.getContext().getAuthentication();
        if (a instanceof CampusFlowAuthentication cfa) return Optional.of(cfa.user());
        return Optional.empty();
    }

    public static CurrentUser user() {
        return optional().orElseThrow(() -> ApiException.forbidden("Authentication required"));
    }

    /** Returns the scope for a permission or throws 403. Backend enforcement for every protected call. */
    public static AccessScope require(String permission) {
        AccessScope s = user().scope(permission);
        if (s == null) throw ApiException.forbidden("Missing permission " + permission);
        return s;
    }
}
