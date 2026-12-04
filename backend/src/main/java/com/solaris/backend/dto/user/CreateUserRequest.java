package com.solaris.backend.dto.user;

import com.solaris.backend.entity.UserRole;
import com.solaris.backend.validation.BcryptPasswordLength;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateUserRequest {
    @NotBlank
    @Size(min = 2, max = 120)
    private String name;

    @NotBlank
    @Email
    @Size(max = 254)
    private String email;

    @NotBlank
    @Size(min = 8)
    @BcryptPasswordLength
    private String password;

    @NotNull
    private UserRole role;

    @Size(max = 30)
    private String phone;

    private boolean enabled = true;
}
