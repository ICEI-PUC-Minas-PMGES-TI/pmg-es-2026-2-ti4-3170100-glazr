package com.glazr.authentication.application;

import java.util.Set;
import java.util.UUID;

public record UserAuthorizationChanged(Set<UUID> userIds) {
    public UserAuthorizationChanged {
        userIds = Set.copyOf(userIds);
    }

    public static UserAuthorizationChanged forUser(UUID userId) {
        return new UserAuthorizationChanged(Set.of(userId));
    }
}
