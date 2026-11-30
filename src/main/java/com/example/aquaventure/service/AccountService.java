package com.example.aquaventure.service;

import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.example.aquaventure.dto.portal.Summary;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.exception.ResourceNotFoundException;
import com.example.aquaventure.repository.UserRepository;

/** The signed-in user's own account (any role): personal details and password. */
@Service
public class AccountService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public AccountService(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> get(Long userId) {
        return toMap(load(userId));
    }

    @Transactional
    public Map<String, Object> update(Long userId, String firstname, String lastname, String phone, String country,
                                      String profilePictureUrl) {
        User user = load(userId);
        user.setFirstname(firstname.trim());
        user.setLastname(lastname.trim());
        user.setPhone(blankToNull(phone));
        user.setCountry(blankToNull(country));
        user.setProfilePictureUrl(blankToNull(profilePictureUrl));
        return toMap(userRepository.save(user));
    }

    @Transactional
    public void changePassword(Long userId, String currentPassword, String newPassword) {
        User user = load(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPassword())) {
            throw new ConflictException("WRONG_PASSWORD", "Your current password is incorrect");
        }
        if (passwordEncoder.matches(newPassword, user.getPassword())) {
            throw new ConflictException("SAME_PASSWORD", "Choose a password you haven't used before");
        }
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    private User load(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private static Map<String, Object> toMap(User u) {
        return Summary.of("id", u.getId(), "firstname", u.getFirstname(), "lastname", u.getLastname(), "email", u.getEmail(),
                "phone", u.getPhone(), "country", u.getCountry() != null ? u.getCountry() : u.getNationality(),
                "profilePictureUrl", u.getProfilePictureUrl(), "role", u.getRole(), "status", u.getStatus(),
                "createdAt", u.getCreatedAt(), "lastLoginAt", u.getLastLoginAt());
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
