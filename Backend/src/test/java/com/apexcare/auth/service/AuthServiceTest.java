package com.apexcare.auth.service;

import com.apexcare.auth.dto.LoginRequest;
import com.apexcare.auth.dto.RegisterRequest;
import com.apexcare.auth.exception.ApiException;
import com.apexcare.auth.model.Role;
import com.apexcare.auth.model.User;
import com.apexcare.auth.repository.UserRepository;
import com.apexcare.auth.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtService jwtService;

    private AuthService service;

    @BeforeEach
    void setUp() {
        service = new AuthService(userRepository, passwordEncoder, jwtService);
    }

    @Test
    void shouldNormalizeRegistrationEmailAndHashPassword() {
        when(userRepository.existsByEmail("person@example.test")).thenReturn(false);
        when(passwordEncoder.encode("secret1")).thenReturn("encoded-password");
        when(userRepository.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        RegisterRequest request = new RegisterRequest();
        request.setName(" Example Person ");
        request.setEmail(" PERSON@EXAMPLE.TEST ");
        request.setPassword("secret1");
        request.setRole(Role.PATIENT);

        service.register(request);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        assertEquals("Example Person", captor.getValue().getName());
        assertEquals("person@example.test", captor.getValue().getEmail());
        assertEquals("encoded-password", captor.getValue().getPassword());
        assertEquals(Role.PATIENT, captor.getValue().getRole());
    }

    @Test
    void shouldRejectPublicAdminRegistration() {
        RegisterRequest request = new RegisterRequest();
        request.setRole(Role.ADMIN);

        ApiException error = assertThrows(ApiException.class, () -> service.register(request));

        assertEquals(400, error.getStatus().value());
        verify(userRepository, never()).save(any());
    }

    @Test
    void shouldRejectLoginWhenPasswordDoesNotMatch() {
        User user = new User();
        user.setEmail("person@example.test");
        user.setPassword("encoded-password");
        when(userRepository.findByEmail("person@example.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "encoded-password")).thenReturn(false);
        LoginRequest request = new LoginRequest();
        request.setEmail(" PERSON@EXAMPLE.TEST ");
        request.setPassword("wrong");

        ApiException error = assertThrows(ApiException.class, () -> service.login(request));

        assertEquals(401, error.getStatus().value());
        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void shouldRejectDuplicateRegistrationEmail() {
        when(userRepository.existsByEmail("person@example.test")).thenReturn(true);
        RegisterRequest request = new RegisterRequest();
        request.setName("Example Person");
        request.setEmail("PERSON@example.test");
        request.setPassword("secret1");
        request.setRole(Role.PATIENT);

        ApiException error = assertThrows(ApiException.class, () -> service.register(request));

        assertEquals(409, error.getStatus().value());
        verify(userRepository, never()).save(any());
    }

    @Test
    void shouldGenerateBearerTokenForValidCredentials() {
        User user = new User();
        user.setName("Example Person");
        user.setEmail("person@example.test");
        user.setPassword("encoded-password");
        user.setRole(Role.PATIENT);
        when(userRepository.findByEmail("person@example.test")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret1", "encoded-password")).thenReturn(true);
        when(jwtService.generateToken(user)).thenReturn("test-jwt");
        LoginRequest request = new LoginRequest();
        request.setEmail(" PERSON@EXAMPLE.TEST ");
        request.setPassword("secret1");

        var response = service.login(request);

        assertEquals("test-jwt", response.getToken());
        assertEquals("Bearer", response.getType());
        assertEquals("person@example.test", response.getUser().getEmail());
    }

    @Test
    void shouldRejectLoginForUnknownEmail() {
        when(userRepository.findByEmail("missing@example.test")).thenReturn(Optional.empty());
        LoginRequest request = new LoginRequest();
        request.setEmail("missing@example.test");
        request.setPassword("secret1");

        ApiException error = assertThrows(ApiException.class, () -> service.login(request));

        assertEquals(401, error.getStatus().value());
        verify(passwordEncoder, never()).matches(any(), any());
    }
}
