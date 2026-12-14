package com.medicalsystem.task;

import com.medicalsystem.security.HospitalAccessService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class TaskService {

    private final JdbcTemplate jdbc;
    private final HospitalAccessService hospitalAccessService;

    public TaskService(
            JdbcTemplate jdbc,
            HospitalAccessService hospitalAccessService
    ) {
        this.jdbc = jdbc;
        this.hospitalAccessService = hospitalAccessService;
    }

    // Sprawdzenie, czy zapytanie SQL zwraca TRUE
    private boolean exists(String sql, Object... params) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(sql, Boolean.class, params)
        );
    }

    // Pobranie ID zalogowanego użytkownika
    private Long getUserId(String username) {

        List<Long> ids = jdbc.queryForList(
                """
                SELECT id
                FROM users
                WHERE username = ?
                  AND active = TRUE
                """,
                Long.class,
                username
        );

        if (ids.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Nieaktywne konto"
            );
        }

        return ids.get(0);
    }

    // Sprawdzenie dostępu do szpitala
    private void requireHospitalAccess(
            String username,
            Long hospitalId
    ) {
        if (!hospitalAccessService.hasActiveHospitalAccess(
                username,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak dostępu do wskazanego szpitala"
            );
        }
    }

    // Sprawdzenie, czy oddział należy do szpitala
    private void validateWard(
            Long hospitalId,
            Long wardId
    ) {
        boolean valid = exists(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM wards
                    WHERE id = ?
                      AND hospital_id = ?
                )
                """,
                wardId,
                hospitalId
        );

        if (!valid) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy oddział docelowy"
            );
        }
    }

    // Sprawdzenie, czy użytkownik jest autorem zadania
    private boolean isCreator(
            Long userId,
            Long hospitalId,
            Long taskId
    ) {
        return exists(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM tasks
                    WHERE id = ?
                      AND hospital_id = ?
                      AND created_by = ?
                )
                """,
                taskId,
                hospitalId,
                userId
        );
    }

    private void requireCreator(
            Long userId,
            Long hospitalId,
            Long taskId
    ) {
        if (!isCreator(userId, hospitalId, taskId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Tylko autor może zmienić zadanie"
            );
        }
    }

    // Sprawdzenie roli odbiorcy i przypisania do oddziału
    private boolean canReceive(
            Long userId,
            Long hospitalId,
            Long taskId
    ) {
        return exists(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM tasks t

                    JOIN staff_assignments sa
                      ON sa.hospital_id = t.hospital_id

                    JOIN staff_wards sw
                      ON sw.staff_assignment_id = sa.id
                     AND sw.hospital_id = t.hospital_id
                     AND sw.ward_id = t.target_ward_id

                    JOIN task_target_roles tr
                      ON tr.task_id = t.id
                     AND tr.role_id = sa.role_id

                    WHERE t.id = ?
                      AND t.hospital_id = ?
                      AND sa.user_id = ?
                      AND sa.active = TRUE
                )
                """,
                taskId,
                hospitalId,
                userId
        );
    }

    // Rejestrowanie zmiany statusu
    private void saveStatus(
            Long taskId,
            String status,
            Long userId
    ) {
        jdbc.update(
                """
                INSERT INTO task_status_history (
                    task_id,
                    status,
                    changed_by
                )
                VALUES (?, ?, ?)
                """,
                taskId,
                status,
                userId
        );
    }

    // ==================================================
    // TWORZENIE ZADANIA
    // ==================================================

    @Transactional
    public Long createTask(
            String username,
            Long hospitalId,
            Long targetWardId,
            Long hospitalStayId,
            String title,
            String description,
            List<String> targetRoles
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        boolean canCreate = exists(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM staff_assignments sa

                    JOIN roles r
                      ON r.id = sa.role_id

                    JOIN staff_wards sw
                      ON sw.staff_assignment_id = sa.id
                     AND sw.hospital_id = sa.hospital_id

                    WHERE sa.user_id = ?
                      AND sa.hospital_id = ?
                      AND sa.active = TRUE
                      AND r.code IN ('DOCTOR', 'NURSE')
                )
                """,
                userId,
                hospitalId
        );

        if (!canCreate) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do tworzenia zadań"
            );
        }

        validateWard(hospitalId, targetWardId);

        if (hospitalStayId != null) {

            boolean validStay = exists(
                    """
                    SELECT EXISTS (
                        SELECT 1
                        FROM hospital_stays
                        WHERE id = ?
                          AND hospital_id = ?
                          AND discharged_at IS NULL
                    )
                    """,
                    hospitalStayId,
                    hospitalId
            );

            if (!validStay) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Nieprawidłowa hospitalizacja"
                );
            }
        }

        if (title == null
                || title.isBlank()
                || title.length() > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy tytuł"
            );
        }

        if (targetRoles == null || targetRoles.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wybierz role odbiorców"
            );
        }

        List<String> roles = targetRoles.stream()
                .distinct()
                .toList();

        List<String> allowedRoles = List.of(
                "DOCTOR",
                "NURSE",
                "TECHNICIAN"
        );

        for (String role : roles) {

            if (!allowedRoles.contains(role)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Nieprawidłowa rola: " + role
                );
            }

            boolean roleExists = exists(
                    """
                    SELECT EXISTS (
                        SELECT 1
                        FROM roles
                        WHERE code = ?
                    )
                    """,
                    role
            );

            if (!roleExists) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Brak roli w bazie: " + role
                );
            }
        }

        Long taskId = jdbc.queryForObject(
                """
                INSERT INTO tasks (
                    hospital_id,
                    target_ward_id,
                    hospital_stay_id,
                    title,
                    description,
                    status,
                    created_by
                )
                VALUES (?, ?, ?, ?, ?, 'OPEN', ?)
                RETURNING id
                """,
                Long.class,
                hospitalId,
                targetWardId,
                hospitalStayId,
                title.trim(),
                description,
                userId
        );

        for (String role : roles) {

            jdbc.update(
                    """
                    INSERT INTO task_target_roles (
                        task_id,
                        role_id
                    )
                    SELECT ?, id
                    FROM roles
                    WHERE code = ?
                    """,
                    taskId,
                    role
            );
        }

        saveStatus(taskId, "OPEN", userId);

        return taskId;
    }

    // ==================================================
    // PRZYJMOWANIE ZADANIA
    // ==================================================

    @Transactional
    public void acceptTask(
            String username,
            Long hospitalId,
            Long taskId
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        if (!canReceive(userId, hospitalId, taskId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do przyjęcia zadania"
            );
        }

        int changed = jdbc.update(
                """
                UPDATE tasks
                SET status = 'IN_PROGRESS',
                    accepted_by = ?,
                    accepted_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND hospital_id = ?
                  AND status = 'OPEN'
                """,
                userId,
                taskId,
                hospitalId
        );

        if (changed != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Zadanie nie jest otwarte"
            );
        }

        saveStatus(taskId, "IN_PROGRESS", userId);
    }

    // ==================================================
    // ANULOWANIE ZADANIA
    // ==================================================

    @Transactional
    public void cancelTask(
            String username,
            Long hospitalId,
            Long taskId
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        requireCreator(userId, hospitalId, taskId);

        int changed = jdbc.update(
                """
                UPDATE tasks
                SET status = 'CANCELLED'
                WHERE id = ?
                  AND hospital_id = ?
                  AND status = 'OPEN'
                """,
                taskId,
                hospitalId
        );

        if (changed != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Anulować można tylko otwarte zadanie"
            );
        }

        saveStatus(taskId, "CANCELLED", userId);
    }

    // ==================================================
    // EDYCJA ZADANIA
    // ==================================================

    @Transactional
    public void editTask(
            String username,
            Long hospitalId,
            Long taskId,
            Long targetWardId,
            String title,
            String description
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        requireCreator(userId, hospitalId, taskId);

        validateWard(hospitalId, targetWardId);

        if (title == null
                || title.isBlank()
                || title.length() > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy tytuł"
            );
        }

        List<TaskEditSnapshot> rows = jdbc.query(
                """
                SELECT
                    title,
                    description,
                    target_ward_id
                FROM tasks
                WHERE id = ?
                  AND hospital_id = ?
                  AND status = 'OPEN'
                FOR UPDATE
                """,
                (rs, rowNum) -> new TaskEditSnapshot(
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getLong("target_ward_id")
                ),
                taskId,
                hospitalId
        );

        if (rows.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Edycja tylko otwartego zadania"
            );
        }

        TaskEditSnapshot previous = rows.get(0);

        jdbc.update(
                """
                UPDATE tasks
                SET title = ?,
                    description = ?,
                    target_ward_id = ?
                WHERE id = ?
                  AND hospital_id = ?
                  AND status = 'OPEN'
                """,
                title.trim(),
                description,
                targetWardId,
                taskId,
                hospitalId
        );

        jdbc.update(
                """
                INSERT INTO task_change_history (
                    task_id,
                    changed_by,
                    action,
                    previous_title,
                    previous_description,
                    previous_target_ward_id,
                    new_title,
                    new_description,
                    new_target_ward_id
                )
                VALUES (
                    ?, ?, 'EDITED', ?, ?, ?, ?, ?, ?
                )
                """,
                taskId,
                userId,
                previous.title(),
                previous.description(),
                previous.targetWardId(),
                title.trim(),
                description,
                targetWardId
        );
    }

    private record TaskEditSnapshot(
            String title,
            String description,
            Long targetWardId
    ) {}

    // ==================================================
    // ZAKOŃCZENIE ZADANIA
    // ==================================================

    @Transactional
    public void completeTask(
            String username,
            Long hospitalId,
            Long taskId
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        if (!canReceive(userId, hospitalId, taskId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do wykonania zadania"
            );
        }

        int updated = jdbc.update(
                """
                UPDATE tasks
                SET status = 'COMPLETED',
                    completed_by = ?,
                    completed_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND hospital_id = ?
                  AND status = 'IN_PROGRESS'
                  AND accepted_by = ?
                """,
                userId,
                taskId,
                hospitalId,
                userId
        );

        if (updated != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Zadanie nie jest przyjęte przez tego użytkownika"
            );
        }

        saveStatus(taskId, "COMPLETED", userId);
    }

    // ==================================================
    // POBIERANIE LISTY ZADAŃ
    // ==================================================

    public record TaskSummary(
            Long id,
            Long hospitalStayId,
            Long targetWardId,
            String title,
            String description,
            String status,
            Long createdBy,
            Long completedBy,
            Long acceptedBy
    ) {}

    @Transactional(readOnly = true)
    public List<TaskSummary> getVisibleTasks(
            String username,
            Long hospitalId
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        return jdbc.query(
                """
                SELECT
                    t.id,
                    t.hospital_stay_id,
                    t.target_ward_id,
                    t.title,
                    t.description,
                    t.status,
                    t.created_by,
                    t.completed_by,
                    t.accepted_by
                FROM tasks t
                WHERE t.hospital_id = ?
                  AND EXISTS (
                      SELECT 1
                      FROM staff_assignments sa
                      WHERE sa.user_id = ?
                        AND sa.hospital_id = t.hospital_id
                        AND sa.active = TRUE
                        AND (
                            t.created_by = ?
                            OR EXISTS (
                                SELECT 1
                                FROM staff_wards sw
                                JOIN task_target_roles tr
                                  ON tr.task_id = t.id
                                 AND tr.role_id = sa.role_id
                                WHERE sw.staff_assignment_id = sa.id
                                  AND sw.hospital_id = t.hospital_id
                                  AND sw.ward_id = t.target_ward_id
                            )
                        )
                  )
                ORDER BY t.created_at DESC, t.id DESC
                """,
                (rs, rowNum) -> new TaskSummary(
                        rs.getLong("id"),
                        rs.getObject("hospital_stay_id", Long.class),
                        rs.getLong("target_ward_id"),
                        rs.getString("title"),
                        rs.getString("description"),
                        rs.getString("status"),
                        rs.getLong("created_by"),
                        rs.getObject("completed_by", Long.class),
                        rs.getObject("accepted_by", Long.class)
                ),
                hospitalId,
                userId,
                userId
        );
    }

    // ==================================================
    // HISTORIA ZADANIA
    // ==================================================

    public record TaskHistoryEntry(
            String action,
            String changedAt,
            Long changedBy
    ) {}

    @Transactional(readOnly = true)
    public List<TaskHistoryEntry> getHistory(
            String username,
            Long hospitalId,
            Long taskId
    ) {
        Long userId = getUserId(username);

        requireHospitalAccess(username, hospitalId);

        boolean allowed =
                isCreator(userId, hospitalId, taskId)
                        || canReceive(userId, hospitalId, taskId);

        if (!allowed) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak dostępu do historii zadania"
            );
        }

        return jdbc.query(
                """
                SELECT
                    action,
                    changed_at,
                    changed_by
                FROM (
                    SELECT
                        status AS action,
                        changed_at,
                        changed_by
                    FROM task_status_history
                    WHERE task_id = ?

                    UNION ALL

                    SELECT
                        action,
                        changed_at,
                        changed_by
                    FROM task_change_history
                    WHERE task_id = ?
                ) h
                ORDER BY changed_at, action
                """,
                (rs, rowNum) -> new TaskHistoryEntry(
                        rs.getString("action"),
                        rs.getObject(
                                "changed_at",
                                OffsetDateTime.class
                        ).toString(),
                        rs.getLong("changed_by")
                ),
                taskId,
                taskId
        );
    }
}