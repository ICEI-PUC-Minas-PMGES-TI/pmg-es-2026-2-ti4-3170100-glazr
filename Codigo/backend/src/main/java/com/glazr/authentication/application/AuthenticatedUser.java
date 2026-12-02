package com.glazr.authentication.application;

import com.fasterxml.jackson.annotation.JsonIgnore;

import java.io.Serializable;
import java.util.List;
import java.util.UUID;

public record AuthenticatedUser(
        UUID id,
        String email,
        String displayName,
        boolean active,
        String accountType,
        List<String> profiles,
        List<String> permissions,
        List<String> authenticationMethods,
        @JsonIgnore long authorizationVersion
) implements Serializable {
}
