package com.example.aquaventure.dto.admin;

import jakarta.validation.constraints.Size;

/** Optional free-text reason for suspend / status changes / report resolution. */
public record ReasonRequest(@Size(max = 1000) String reason) {
}
