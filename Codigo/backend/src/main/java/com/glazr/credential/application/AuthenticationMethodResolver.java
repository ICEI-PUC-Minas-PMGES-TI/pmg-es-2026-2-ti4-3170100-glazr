package com.glazr.credential.application;

import com.glazr.credential.domain.AuthenticationMethod;
import com.glazr.credential.infrastructure.ExternalIdentityEntity;
import com.glazr.credential.infrastructure.ExternalIdentityRepository;
import com.glazr.credential.infrastructure.PasswordCredentialRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class AuthenticationMethodResolver {

    private final PasswordCredentialRepository passwords;
    private final ExternalIdentityRepository externalIdentities;

    public AuthenticationMethodResolver(PasswordCredentialRepository passwords,
                                        ExternalIdentityRepository externalIdentities) {
        this.passwords = passwords;
        this.externalIdentities = externalIdentities;
    }

    public List<AuthenticationMethod> resolve(UUID userId) {
        List<AuthenticationMethod> methods = new ArrayList<>();
        if (passwords.existsById(userId)) methods.add(AuthenticationMethod.PASSWORD);
        if (externalIdentities.existsByUserIdAndProvider(userId, ExternalIdentityEntity.GOOGLE)) {
            methods.add(AuthenticationMethod.GOOGLE);
        }
        return List.copyOf(methods);
    }
}
