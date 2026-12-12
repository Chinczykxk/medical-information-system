
package com.medicalsystem.task;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import com.medicalsystem.security.HospitalAccessService;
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

    private boolean exists(String sql, Object... params) {
        return Boolean.TRUE.equals(
                jdbc.queryForObject(sql, Boolean.class, params)
        );
    }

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

        // Tylko uprawniony lekarz lub pielęgniarka
        // przypisany do oddziału w tym szpitalu.
        boolean canCreate = exists(
                """
                SELECT EXISTS (
                    SELECT 1
                    FROM staff_assignments sa
                    JOIN roles r ON r.id = sa.role_id
                    JOIN staff_wards sw
                      ON sw.staff_assignment_id = sa.id
                     AND sw.hospital_id = sa.hospital_id
                    WHERE sa.user_id = ?
                      AND sa.hospital_id = ?
                      AND sa.active = TRUE
                      AND r.code IN ('DOCTOR', 'NURSE')
                )
                """,
                userId, hospitalId
        );

        if (!canCreate) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do tworzenia zadań"
            );
        }

        // Oddział docelowy musi należeć do tego szpitala.
        if (!exists(
                """
                SELECT EXISTS (
                    SELECT 1 FROM wards
                    WHERE id = ? AND hospital_id = ?
                )
                """,
                targetWardId, hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowy oddział docelowy"
            );
        }

        // Opcjonalna hospitalizacja musi być aktywna
        // i należeć do tego samego szpitala.
        if (hospitalStayId != null && !exists(
                """
                SELECT EXISTS (
                    SELECT 1 FROM hospital_stays
                    WHERE id = ?
                      AND hospital_id = ?
                      AND discharged_at IS NULL
                )
                """,
                hospitalStayId, hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Nieprawidłowa hospitalizacja"
            );
        }

        if (title == null || title.isBlank()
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

        for (String role : roles) {
            if (!List.of(
                    "DOCTOR", "NURSE", "TECHNICIAN"
            ).contains(role)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Nieprawidłowa rola: " + role
                );
            }
        }

        // Sprawdzamy, czy role istnieją w bazie.
        for (String role : roles) {
            if (!exists(
                    "SELECT EXISTS (SELECT 1 FROM roles WHERE code = ?)",
                    role
            )) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Brak roli w bazie: " + role
                );
            }
        }

        // Tworzenie zadania.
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

        // Role, którym zadanie ma się wyświetlać.
        for (String role : roles) {
            jdbc.update(
                    """
                    INSERT INTO task_target_roles
                        (task_id, role_id)
                    SELECT ?, id
                    FROM roles
                    WHERE code = ?
                    """,
                    taskId, role
            );
        }

        // Pierwszy wpis historii statusu.
        jdbc.update(
                """
                INSERT INTO task_status_history
                    (task_id, status, changed_by)
                VALUES (?, 'OPEN', ?)
                """,
                taskId, userId
        );

        return taskId;
    }

    @Transactional
    public void completeTask(
            String username,
            Long hospitalId,
            Long taskId
    ) {
        Long userId = getUserId(username);

        // Wykonawca musi mieć aktywne przypisanie
        // do oddziału docelowego i właściwą rolę.
        boolean canComplete = exists(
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
                taskId, hospitalId, userId
        );

        if (!canComplete) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnień do wykonania zadania"
            );
        }

        // Zmiana statusu tylko z OPEN na COMPLETED.
        int updated = jdbc.update(
                """
                UPDATE tasks
                SET status = 'COMPLETED',
                    completed_by = ?,
                    completed_at = CURRENT_TIMESTAMP
                WHERE id = ?
                  AND hospital_id = ?
                  AND status = 'OPEN'
                """,
                userId, taskId, hospitalId
        );

        if (updated != 1) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Zadanie nie jest już otwarte"
            );
        }

        // Historia wykonania.
        jdbc.update(
                """
                INSERT INTO task_status_history
                    (task_id, status, changed_by)
                VALUES (?, 'COMPLETED', ?)
                """,
                taskId, userId
        );
    }

    public record TaskSummary(
            Long id,
            Long hospitalStayId,
            Long targetWardId,
            String title,
            String description,
            String status,
            Long createdBy,
            Long completedBy
    ) {}

    @Transactional(readOnly = true)
    public List<TaskSummary> getVisibleTasks(
            String username,
            Long hospitalId
    ) {
        Long userId = getUserId(username);

        // Najpierw sprawdzamy dostęp do szpitala.
        // Samo zalogowanie nie uprawnia do odczytu
        // danych wszystkich szpitali w systemie.
        if (!hospitalAccessService.hasActiveHospitalAccess(
                username,
                hospitalId
        )) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak dostępu do wskazanego szpitala"
            );
        }

        // Dalej pozostaje dotychczasowe zapytanie,
        // które filtruje zadania według roli i oddziału.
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
                    t.completed_by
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
                        rs.getObject("completed_by", Long.class)
                ),
                hospitalId,
                userId,
                userId
        );
    }

}
