package com.example.aquaventure.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import com.example.aquaventure.entity.Role;
import com.example.aquaventure.entity.User;
import com.example.aquaventure.exception.ConflictException;
import com.example.aquaventure.repository.UserRepository;

class AccountServiceTest {

    private final UserRepository repo = mock(UserRepository.class);
    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    private final AccountService service = new AccountService(repo, encoder);
    private User user;

    @BeforeEach
    void setUp() {
        user = new User();
        user.setId(7L);
        user.setFirstname("Nuwan");
        user.setLastname("Perera");
        user.setEmail("nuwan@example.com");
        user.setRole(Role.SCHOOL_ADMIN);
        user.setPassword(encoder.encode("Old@Pass1"));
        when(repo.findById(7L)).thenReturn(Optional.of(user));
        when(repo.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void changePassword_withCorrectCurrentPassword_updatesHash() {
        service.changePassword(7L, "Old@Pass1", "New@Pass2");
        assertThat(encoder.matches("New@Pass2", user.getPassword())).isTrue();
    }

    @Test
    void changePassword_wrongCurrentPassword_isRejected() {
        assertThatThrownBy(() -> service.changePassword(7L, "nope", "New@Pass2"))
                .isInstanceOf(ConflictException.class).hasMessageContaining("incorrect");
    }

    @Test
    void changePassword_samePassword_isRejected() {
        assertThatThrownBy(() -> service.changePassword(7L, "Old@Pass1", "Old@Pass1")).isInstanceOf(ConflictException.class);
    }

    @Test
    void update_changesPersonalDetails() {
        var result = service.update(7L, " Kasun ", "Silva", "+94 77 000 1111", "Sri Lanka", "");
        assertThat(result.get("firstname")).isEqualTo("Kasun");
        assertThat(user.getPhone()).isEqualTo("+94 77 000 1111");
        assertThat(user.getProfilePictureUrl()).isNull();
    }
}
