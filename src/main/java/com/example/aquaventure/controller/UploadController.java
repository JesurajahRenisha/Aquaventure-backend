package com.example.aquaventure.controller;

import java.util.Map;
import java.util.Set;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.example.aquaventure.dto.common.ApiResponse;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.security.UserPrincipal;
import com.example.aquaventure.service.storage.FileStorageService;
import com.example.aquaventure.service.storage.StoredFile;

/**
 * Uploads an image through the existing {@link FileStorageService} and returns its public URL.
 * Forms then send that URL in their JSON payload (imageUrl, photoUrl, logoUrl, ...).
 */
@RestController
@RequestMapping("/api/uploads")
@PreAuthorize("isAuthenticated()")
public class UploadController {

    private static final Set<String> CATEGORIES =
            Set.of("lessons", "instructors", "equipment", "locations", "schools", "avatars");
    private static final Set<String> IMAGE_TYPES = Set.of("image/jpeg", "image/png");

    private final FileStorageService fileStorageService;

    public UploadController(FileStorageService fileStorageService) {
        this.fileStorageService = fileStorageService;
    }

    @PostMapping(value = "/image", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<Map<String, String>>> uploadImage(@AuthenticationPrincipal UserPrincipal principal,
                                                                        @RequestParam("file") MultipartFile file,
                                                                        @RequestParam(defaultValue = "avatars") String category) {
        if (!CATEGORIES.contains(category)) {
            throw new ConflictException("INVALID_CATEGORY", "Unknown upload category: " + category);
        }
        if (file.getContentType() == null || !IMAGE_TYPES.contains(file.getContentType())) {
            throw new ConflictException("INVALID_FILE_TYPE", "Only JPG and PNG images can be uploaded");
        }
        StoredFile stored = fileStorageService.store(file, "images/" + category, String.valueOf(principal.getId()));
        String url = "/uploads/" + stored.storedPath();
        return ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.ok(Map.of("url", url)));
    }
}
