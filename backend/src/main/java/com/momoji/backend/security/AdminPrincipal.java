package com.momoji.backend.security;

public record AdminPrincipal(String id, String email, String role) {
}
