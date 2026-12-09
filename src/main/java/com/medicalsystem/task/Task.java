
package com.medicalsystem.task;

import jakarta.persistence.*;
import java.time.OffsetDateTime;

@Entity
@Table(name = "tasks")
public class Task {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "hospital_id", nullable = false)
    private Long hospitalId;

    @Column(name = "target_ward_id", nullable = false)
    private Long targetWardId;

    @Column(name = "hospital_stay_id")
    private Long hospitalStayId;

    @Column(nullable = false)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(nullable = false)
    private String status = "OPEN";

    @Column(name = "created_by", nullable = false)
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "completed_by")
    private Long completedBy;

    @Column(name = "completed_at")
    private OffsetDateTime completedAt;

    protected Task() {
    }

    public Task(
            Long hospitalId,
            Long targetWardId,
            Long hospitalStayId,
            String title,
            String description,
            Long createdBy
    ) {
        this.hospitalId = hospitalId;
        this.targetWardId = targetWardId;
        this.hospitalStayId = hospitalStayId;
        this.title = title;
        this.description = description;
        this.createdBy = createdBy;
        this.createdAt = OffsetDateTime.now();
    }

    public void complete(Long userId) {
        this.status = "COMPLETED";
        this.completedBy = userId;
        this.completedAt = OffsetDateTime.now();
    }

    public Long getId() { return id; }
    public Long getHospitalId() { return hospitalId; }
    public Long getTargetWardId() { return targetWardId; }
    public Long getHospitalStayId() { return hospitalStayId; }
    public String getTitle() { return title; }
    public String getStatus() { return status; }
}
