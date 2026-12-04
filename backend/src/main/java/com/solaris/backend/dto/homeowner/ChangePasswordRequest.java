package com.solaris.backend.dto.homeowner;

import com.solaris.backend.validation.BcryptPasswordLength;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ChangePasswordRequest {
    @NotBlank
    @Size(min = 8)
    @BcryptPasswordLength
    private String currentPassword;

    @NotBlank
    @Size(min = 8)
    @BcryptPasswordLength
    private String newPassword;
}
