package com.vsatcompass.api.service;

public interface GoogleTokenVerifier {

    GoogleUserClaims verify(String idToken);

    record GoogleUserClaims(
            String sub,
            String email,
            String fullName,
            String avatarUrl,
            boolean emailVerified
    ) {}
}
