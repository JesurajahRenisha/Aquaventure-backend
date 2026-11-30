package com.example.aquaventure.entity;

public enum Role {
    SURFER,
    SCHOOL_ADMIN,
    COMMUNITY_ADMIN,
    PLATFORM_ADMIN;

    public boolean isAdmin() {
        return this == COMMUNITY_ADMIN || this == PLATFORM_ADMIN;
    }
}
