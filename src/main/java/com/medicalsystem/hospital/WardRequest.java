
package com.medicalsystem.hospital;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record WardRequest(
        @NotBlank
        @Size(max = 150)
        String name
) {
}
