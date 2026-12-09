
package com.medicalsystem.patient;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "hospital_stays")
public class HospitalStay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "patient_id", nullable = false)
    private Long patientId;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    @Column(name = "home_ward_id", nullable = false)
    private Long homeWardId;

    @Column(name = "current_ward_id")
    private Long currentWardId;

    @Column(name = "admitted_at", nullable = false)
    private OffsetDateTime admittedAt;

    @Column(name = "discharged_at")
    private OffsetDateTime dischargedAt;

    @Column(name = "current_status", nullable = false)
    private String currentStatus;

    @Column(name = "current_location_note")
    private String currentLocationNote;

    protected HospitalStay() {
    }

    public HospitalStay(
            Long patientId,
            Long hospitalId,
            Long wardId
    ) {
        this.patientId = patientId;
        this.hospitalId = hospitalId;
        this.homeWardId = wardId;
        this.currentWardId = wardId;
        this.admittedAt = OffsetDateTime.now();
        this.currentStatus = "ON_WARD";
    }

    public Long getId() {
        return id;
    }

    public Long getPatientId() {
        return patientId;
    }

    public Long getHospitalId() {
        return hospitalId;
    }

    public Long getCurrentWardId() {
        return currentWardId;
    }

    public String getCurrentStatus() {
        return currentStatus;
    }
}
