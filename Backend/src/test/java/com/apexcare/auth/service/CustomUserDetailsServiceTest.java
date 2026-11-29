package com.apexcare.auth.service;

import com.apexcare.auth.model.Role;
import com.apexcare.auth.model.User;
import com.apexcare.auth.repository.UserRepository;
import com.apexcare.auth.security.CustomUserDetails;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.core.userdetails.UsernameNotFoundException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock private UserRepository userRepository;

    @Test
    void shouldLoadUserAndPreserveRoleAuthorities() {
        User user = new User();
        user.setEmail("doctor@example.test");
        user.setPassword("hashed");
        user.setRole(Role.DOCTOR);
        when(userRepository.findByEmail("doctor@example.test")).thenReturn(Optional.of(user));

        CustomUserDetails details = (CustomUserDetails) new CustomUserDetailsService(userRepository)
                .loadUserByUsername("doctor@example.test");

        assertEquals("doctor@example.test", details.getUsername());
        assertEquals("hashed", details.getPassword());
        assertEquals("ROLE_DOCTOR", details.getAuthorities().iterator().next().getAuthority());
        verify(userRepository).findByEmail("doctor@example.test");
    }

    @Test
    void shouldThrowWhenEmailIsUnknown() {
        when(userRepository.findByEmail("missing@example.test")).thenReturn(Optional.empty());

        assertThrows(UsernameNotFoundException.class,
                () -> new CustomUserDetailsService(userRepository).loadUserByUsername("missing@example.test"));
    }
}
