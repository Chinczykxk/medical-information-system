
package com.medicalsystem.hospital;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record HospitalRequest(

        @NotBlank
        @Size(max = 255)
        String name,

        @Size(max = 500)
        String address

) {
}
