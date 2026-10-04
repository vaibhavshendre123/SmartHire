package com.example.smarthire.dto.request;

import com.example.smarthire.enums.Role;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public class RegisterRequest {

    @NotBlank(message = "email is required")
    @Email(message = "email must be a valid email address")
    @Size(max = 160, message = "email must be at most 160 characters")
    private String email;

    @NotBlank(message = "password is required")
    @Size(min = 10, max = 72, message = "password must be between 10 and 72 characters")
    private String password;

    /**
     * Self-registration is limited to the two roles a person can legitimately
     * choose. {@link Role#ADMIN} is provisioned by an administrator — see
     * {@code AuthController#register}.
     */
    @NotNull(message = "role is required")
    private Role role;

    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPassword() { return password; }
    public void setPassword(String password) { this.password = password; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
}
