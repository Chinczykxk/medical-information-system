
package com.medicalsystem.hospital;

import jakarta.persistence.*;

@Entity
@Table(name = "wards")
public class Ward {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    protected Ward() {
    }

    public Ward(Long hospitalId, String name) {
        this.hospitalId = hospitalId;
        this.name = name;
    }

    public Long getId() {
        return id;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public String getName() {
        return name;
    }
}
