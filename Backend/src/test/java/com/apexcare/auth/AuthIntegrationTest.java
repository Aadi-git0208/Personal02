/*
 * Decompiled with CFR 0.152.
 * 
 * Could not load the following classes:
 *  com.apexcare.auth.model.Role
 *  com.apexcare.auth.model.User
 *  com.apexcare.auth.repository.UserRepository
 *  com.fasterxml.jackson.databind.JsonNode
 *  com.fasterxml.jackson.databind.ObjectMapper
 *  org.assertj.core.api.Assertions
 *  org.junit.jupiter.api.BeforeEach
 *  org.junit.jupiter.api.Test
 *  org.springframework.beans.factory.annotation.Autowired
 *  org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc
 *  org.springframework.boot.test.context.SpringBootTest
 *  org.springframework.http.MediaType
 *  org.springframework.security.crypto.password.PasswordEncoder
 *  org.springframework.test.web.servlet.MockMvc
 *  org.springframework.test.web.servlet.MvcResult
 *  org.springframework.test.web.servlet.RequestBuilder
 *  org.springframework.test.web.servlet.request.MockMvcRequestBuilders
 *  org.springframework.test.web.servlet.result.MockMvcResultMatchers
 */
package com.apexcare.auth;

import com.apexcare.auth.model.Role;
import com.apexcare.auth.model.User;
import com.apexcare.auth.repository.UserRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.assertj.core.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.test.web.servlet.result.MockMvcResultMatchers;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    AuthIntegrationTest() {
    }

    @BeforeEach
    void cleanDatabase() {
        this.userRepository.deleteAll();
    }

    @Test
    void registerPatientSuccessfully() throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/register", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.registerJson("Rahul", "rahul@gmail.com", "rahul123", "patient"))).andExpect(MockMvcResultMatchers.status().isCreated()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.id", (Object[])new Object[0]).isNumber()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.name", (Object[])new Object[0]).value((Object)"Rahul")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.email", (Object[])new Object[0]).value((Object)"rahul@gmail.com")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.role", (Object[])new Object[0]).value((Object)"patient")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.password", (Object[])new Object[0]).doesNotExist());
    }

    @Test
    void registerDoctorSuccessfully() throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/register", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.registerJson("Dr Sharma", "doctor@gmail.com", "doctor123", "doctor"))).andExpect(MockMvcResultMatchers.status().isCreated()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.role", (Object[])new Object[0]).value((Object)"doctor")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.password", (Object[])new Object[0]).doesNotExist());
    }

    @Test
    void rejectAdminRegistration() throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/register", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.registerJson("Admin", "admin@gmail.com", "admin123", "admin"))).andExpect(MockMvcResultMatchers.status().isBadRequest()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.status", (Object[])new Object[0]).value((Object)400));
    }

    @Test
    void rejectDuplicateEmail() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/register", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.registerJson("Rahul Two", "rahul@gmail.com", "rahul123", "patient"))).andExpect(MockMvcResultMatchers.status().isConflict()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.message", (Object[])new Object[0]).value((Object)"Email is already registered"));
    }

    @Test
    void passwordIsStoredHashed() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        User saved = (User)this.userRepository.findByEmail("rahul@gmail.com").orElseThrow();
        Assertions.assertThat((String)saved.getPassword()).isNotEqualTo((Object)"rahul123");
        Assertions.assertThat((String)saved.getPassword()).startsWith((CharSequence)"$2");
        Assertions.assertThat((boolean)this.passwordEncoder.matches((CharSequence)"rahul123", saved.getPassword())).isTrue();
    }

    @Test
    void loginPatientSuccessfully() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/login", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.loginJson("rahul@gmail.com", "rahul123"))).andExpect(MockMvcResultMatchers.status().isOk()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.token", (Object[])new Object[0]).isNotEmpty()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.type", (Object[])new Object[0]).value((Object)"Bearer")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.user.email", (Object[])new Object[0]).value((Object)"rahul@gmail.com")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.user.role", (Object[])new Object[0]).value((Object)"patient")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.user.password", (Object[])new Object[0]).doesNotExist());
    }

    @Test
    void loginDoctorSuccessfully() throws Exception {
        this.registerUser("Dr Sharma", "doctor@gmail.com", "doctor123", "doctor");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/login", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.loginJson("doctor@gmail.com", "doctor123"))).andExpect(MockMvcResultMatchers.status().isOk()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.token", (Object[])new Object[0]).isNotEmpty()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.user.role", (Object[])new Object[0]).value((Object)"doctor"));
    }

    @Test
    void loginSucceedsWhenBrowserSendsOrigin() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/login", (Object[])new Object[0])
                .header("Origin", "http://localhost:5173")
                .contentType(MediaType.APPLICATION_JSON)
                .content(this.loginJson("rahul@gmail.com", "rahul123")))
                .andExpect(MockMvcResultMatchers.status().isOk())
                .andExpect(MockMvcResultMatchers.jsonPath((String)"$.token", (Object[])new Object[0]).isNotEmpty())
                .andExpect(MockMvcResultMatchers.header().exists("Access-Control-Allow-Origin"));
    }

    @Test
    void rejectInvalidPassword() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/login", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.loginJson("rahul@gmail.com", "wrong-password"))).andExpect(MockMvcResultMatchers.status().isUnauthorized()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.message", (Object[])new Object[0]).value((Object)"Invalid email or password"));
    }

    @Test
    void rejectUnknownEmail() throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/login", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.loginJson("missing@gmail.com", "rahul123"))).andExpect(MockMvcResultMatchers.status().isUnauthorized()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.message", (Object[])new Object[0]).value((Object)"Invalid email or password"));
    }

    @Test
    void loginReturnsJwt() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        String token = this.loginAndGetToken("rahul@gmail.com", "rahul123");
        Assertions.assertThat((Object[])token.split("\\.")).hasSize(3);
    }

    @Test
    void meWorksWithValidJwt() throws Exception {
        this.registerUser("Rahul", "rahul@gmail.com", "rahul123", "patient");
        String token = this.loginAndGetToken("rahul@gmail.com", "rahul123");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/auth/me", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isOk()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.email", (Object[])new Object[0]).value((Object)"rahul@gmail.com")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.role", (Object[])new Object[0]).value((Object)"patient")).andExpect(MockMvcResultMatchers.jsonPath((String)"$.password", (Object[])new Object[0]).doesNotExist());
    }

    @Test
    void meRejectsMissingJwt() throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/auth/me", (Object[])new Object[0])).andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    void meRejectsInvalidJwt() throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/auth/me", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer not-a-valid-token"})).andExpect(MockMvcResultMatchers.status().isUnauthorized());
    }

    @Test
    void patientCanAccessPatientEndpoint() throws Exception {
        String token = this.registerAndLogin("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/patient/test", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isOk()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.message", (Object[])new Object[0]).value((Object)"Patient access granted"));
    }

    @Test
    void patientCannotAccessDoctorEndpoint() throws Exception {
        String token = this.registerAndLogin("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/doctor/test", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void patientCannotAccessAdminEndpoint() throws Exception {
        String token = this.registerAndLogin("Rahul", "rahul@gmail.com", "rahul123", "patient");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/admin/test", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void doctorCanAccessDoctorEndpoint() throws Exception {
        String token = this.registerAndLogin("Dr Sharma", "doctor@gmail.com", "doctor123", "doctor");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/doctor/test", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isOk()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.message", (Object[])new Object[0]).value((Object)"Doctor access granted"));
    }

    @Test
    void doctorCannotAccessAdminEndpoint() throws Exception {
        String token = this.registerAndLogin("Dr Sharma", "doctor@gmail.com", "doctor123", "doctor");
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/admin/test", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isForbidden());
    }

    @Test
    void adminCanAccessAdminEndpoint() throws Exception {
        String token = this.createAdminAndLogin();
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.get((String)"/api/admin/test", (Object[])new Object[0]).header("Authorization", new Object[]{"Bearer " + token})).andExpect(MockMvcResultMatchers.status().isOk()).andExpect(MockMvcResultMatchers.jsonPath((String)"$.message", (Object[])new Object[0]).value((Object)"Admin access granted"));
    }

    private String createAdminAndLogin() throws Exception {
        User admin = new User();
        admin.setName("Administrator");
        admin.setEmail("admin@medicurex.local");
        admin.setPassword(this.passwordEncoder.encode((CharSequence)"admin123"));
        admin.setRole(Role.ADMIN);
        this.userRepository.save(admin);
        return this.loginAndGetToken("admin@medicurex.local", "admin123");
    }

    private String registerAndLogin(String name, String email, String password, String role) throws Exception {
        this.registerUser(name, email, password, role);
        return this.loginAndGetToken(email, password);
    }

    private void registerUser(String name, String email, String password, String role) throws Exception {
        this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/register", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.registerJson(name, email, password, role))).andExpect(MockMvcResultMatchers.status().isCreated());
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = this.mockMvc.perform((RequestBuilder)MockMvcRequestBuilders.post((String)"/api/auth/login", (Object[])new Object[0]).contentType(MediaType.APPLICATION_JSON).content(this.loginJson(email, password))).andExpect(MockMvcResultMatchers.status().isOk()).andReturn();
        JsonNode body = this.objectMapper.readTree(result.getResponse().getContentAsString());
        return body.get("token").asText();
    }

    private String registerJson(String name, String email, String password, String role) {
        return "{\n  \"name\": \"%s\",\n  \"email\": \"%s\",\n  \"password\": \"%s\",\n  \"role\": \"%s\"\n}\n".formatted(name, email, password, role);
    }

    private String loginJson(String email, String password) {
        return "{\n  \"email\": \"%s\",\n  \"password\": \"%s\"\n}\n".formatted(email, password);
    }
}

