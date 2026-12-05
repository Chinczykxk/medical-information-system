
package com.medicalsystem.hospital;

public record WardResponse(
        Long id,
        Long hospitalId,
        String name
) {
}