package com.medicalsystem.task;

import com.medicalsystem.security.HospitalAccessService;

import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.util.Arrays;
import java.util.List;

@Service
public class TaskService {

    private final JdbcTemplate jdbc;
    private final HospitalAccessService hospitalAccessService;

    // WstrzykniÄ™cie obsĹ‚ugi PostgreSQL i dostÄ™pu do szpitali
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

    // Pobranie ID aktywnego uĹĽytkownika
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

    // Sprawdzenie dostÄ™pu do szpitala przez HospitalAccessService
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
                    "Brak dostÄ™pu do wskazanego szpitala"
            );
        }
    }

    // Sprawdzenie, czy oddziaĹ‚ naleĹĽy do wskazanego szpitala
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
                    "NieprawidĹ‚owy oddziaĹ‚ docelowy"
            );
        }
    }

    // Sprawdzenie, czy uĹĽytkownik jest autorem zadania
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

    // Zablokowanie operacji, jeĹ›li uĹĽytkownik nie jest autorem
    private void requireCreator(
            Long userId,
            Long hospitalId,
            Long taskId
    ) {
        if (!isCreator(userId, hospitalId, taskId)) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Tylko autor moĹĽe zmieniÄ‡ zadanie"
            );
        }
    }

    // Sprawdzenie roli odbiorcy i przypisania pracownika do oddziaĹ‚u.Ordynator moĹĽe rĂłwnieĹĽ wykonywaÄ‡ zadania przeznaczone dla lekarza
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

                    JOIN roles staff_role
                      ON staff_role.id = sa.role_id

                    JOIN staff_wards sw
                      ON sw.staff_assignment_id = sa.id
                     AND sw.hospital_id = t.hospital_id
                     AND sw.ward_id = t.target_ward_id

                    JOIN task_target_roles tr
                      ON tr.task_id = t.id

                    JOIN roles target_role
                      ON target_role.id = tr.role_id

                    WHERE t.id = ?
                      AND t.hospital_id = ?
                      AND sa.user_id = ?
                      AND sa.active = TRUE

                      AND (
                          staff_role.id = target_role.id

                          OR (
                              staff_role.code = 'HEAD_DOCTOR'
                              AND target_role.code = 'DOCTOR'
                          )
                      )
                )
                """,
                taskId,
                hospitalId,
                userId
        );
    }

    // Dane roli i oddziaĹ‚u zapisywane podczas zdarzenia
    private record ActorContext(
            String roleCode,
            String wardName
    ) {}

    // Pobranie roli pracownika oraz oddziaĹ‚u docelowego zadania.Korzysta z tabel staff_assignments, roles, tasks i wards
    private ActorContext getActorContext(
            Long userId,
            Long taskId
    ) {
        return jdbc.queryForObject(
                """
                SELECT
                    (
                        SELECT r.code
                        FROM staff_assignments sa

                        JOIN roles r
                          ON r.id = sa.role_id

                        WHERE sa.user_id = ?
                          AND sa.hospital_id = t.hospital_id
                          AND sa.active = TRUE

                        ORDER BY
                            CASE
                                WHEN EXISTS (
                                    SELECT 1
                                    FROM task_target_roles tr
                                    WHERE tr.task_id = t.id
                                      AND tr.role_id = sa.role_id
                                )
                                THEN 0
                                ELSE 1
                            END,
                            sa.id

                        LIMIT 1
                    ) AS role_code,

                    w.name AS ward_name

                FROM tasks t

                JOIN wards w
                  ON w.id = t.target_ward_id
                 AND w.hospital_id = t.hospital_id

                WHERE t.id = ?
                """,
                (rs, rowNum) -> new ActorContext(
                        rs.getString("role_code"),
                        rs.getString("ward_name")
                ),
                userId,
                taskId
        );
    }

    // Zapisanie zmiany statusu w task_status_history.Korzysta z getActorContext, aby zachowaÄ‡ rolÄ™ i oddziaĹ‚
    private void saveStatus(
            Long taskId,
            String status,
            Long userId
    ) {
        ActorContext actor = getActorContext(userId, taskId);

        jdbc.update(
                """
                INSERT INTO task_status_history (
                    task_id,
                    status,
                    changed_by,
                    actor_role_code,
                    event_ward_name
                )
                VALUES (?, ?, ?, ?, ?)
                """,
                taskId,
                status,
                userId,
                actor.roleCode(),
                actor.wardName()
        );
    }

    // Tworzenie zadania i przypisanie rĂłl uprawnionych do wykonania.Sprawdza uĹĽytkownika, szpital, oddziaĹ‚ i ewentualnÄ… hospitalizacjÄ™
    // Zapisuje dane w tasks, task_target_roles i task_status_history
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

                      AND r.code IN (
                          'DOCTOR',
                          'HEAD_DOCTOR',
                          'NURSE'
                      )
                )
                """,
                userId,
                hospitalId
        );

        if (!canCreate) {
            throw new ResponseStatusException(
                    HttpStatus.FORBIDDEN,
                    "Brak uprawnieĹ„ do tworzenia zadaĹ„"
            );
        }

        validateWard(hospitalId, targetWardId);

        if (hospitalStayId != null) {
            // Sprawdzenie poprawnoĹ›ci i aktywnoĹ›ci hospitalizacji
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
                        "NieprawidĹ‚owa hospitalizacja"
                );
            }

            // Sprawdzenie dostÄ™pu pracownika do hospitalizacji
            boolean canAccessStay = exists(
                    """
                    SELECT EXISTS (
                        SELECT 1
                        FROM hospital_stays hs

                        JOIN staff_assignments sa
                          ON sa.hospital_id = hs.hospital_id

                        JOIN staff_wards sw
                          ON sw.staff_assignment_id = sa.id
                         AND sw.hospital_id = hs.hospital_id

                        JOIN roles r
                          ON r.id = sa.role_id

                        WHERE hs.id = ?
                          AND hs.hospital_id = ?
                          AND sa.user_id = ?
                          AND sa.active = TRUE

                          AND r.code IN (
                              'DOCTOR',
                              'HEAD_DOCTOR',
                              'NURSE'
                          )

                          AND (
                              sw.ward_id = hs.home_ward_id
                              OR sw.ward_id = hs.current_ward_id
                          )
                    )
                    """,
                    hospitalStayId,
                    hospitalId,
                    userId
            );

            if (!canAccessStay) {
                throw new ResponseStatusException(
                        HttpStatus.FORBIDDEN,
                        "Brak dostÄ™pu do hospitalizacji pacjenta"
                );
            }
        }


        if (title == null
                || title.isBlank()
                || title.length() > 100) {

            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "NieprawidĹ‚owy tytuĹ‚"
            );
        }

        if (targetRoles == null || targetRoles.isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Wybierz role odbiorcĂłw"
            );
        }

        List<String> roles = targetRoles.stream()
                .distinct()
                .toList();

        List<String> allowedRoles = List.of(
                "DOCTOR",
                "HEAD_DOCTOR",
                "NURSE",
                "TECHNICIAN"
        );

        for (String role : roles) {

            if (!allowedRoles.contains(role)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "NieprawidĹ‚owa rola: " + role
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

    // PrzyjÄ™cie otwartego zadania przez uprawnionego pracownika.Korzysta z canReceive i zapisuje status IN_PROGRESS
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
                    "Brak uprawnieĹ„ do przyjÄ™cia zadania"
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

    // Anulowanie wĹ‚asnego zadania, jeĹ›li ma status OPEN.Zmienia status w tasks i zapisuje zdarzenie w historii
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
                    "AnulowaÄ‡ moĹĽna tylko otwarte zadanie"
            );
        }

        saveStatus(taskId, "CANCELLED", userId);
    }

    // Poprzednie dane zadania potrzebne do zapisania historii edycji
    private record TaskEditSnapshot(
            String title,
            String description,
            Long targetWardId
    ) {}

    // Edycja wĹ‚asnego otwartego zadania.Pobiera poprzednie dane i zapisuje zmianÄ™ w task_change_history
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
                    "NieprawidĹ‚owy tytuĹ‚"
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

        ActorContext actor = getActorContext(userId, taskId);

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
                    new_target_ward_id,
                    actor_role_code,
                    event_ward_name
                )
                VALUES (
                    ?, ?, 'EDITED',
                    ?, ?, ?,
                    ?, ?, ?,
                    ?, ?
                )
                """,
                taskId,
                userId,
                previous.title(),
                previous.description(),
                previous.targetWardId(),
                title.trim(),
                description,
                targetWardId,
                actor.roleCode(),
                actor.wardName()
        );
    }

    // ZakoĹ„czenie zadania przez osobÄ™, ktĂłra wczeĹ›niej je przyjÄ™Ĺ‚a .Zapisuje COMPLETED, completed_by i completed_at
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
                    "Brak uprawnieĹ„ do wykonania zadania"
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
                    "Zadanie nie jest przyjÄ™te przez tego uĹĽytkownika"
            );
        }

        saveStatus(taskId, "COMPLETED", userId);
    }

    // Dane jednego zadania wysyĹ‚ane do React
    public record TaskSummary(
            Long id,
            Long hospitalStayId,
            Long targetWardId,
            String title,
            String description,
            String status,
            Long createdBy,
            Long completedBy,
            Long acceptedBy,
            String creatorName,
            String acceptedByName,
            List<String> targetRoles
    ) {}

    // Pobranie zadaĹ„ widocznych dla pracownika w wybranym szpitalu .Korzysta z tasks, users, staff_assignments i task_target_roles
    // Autor widzi wĹ‚asne zadania, odbiorca tylko zadania dla swojej roli i oddziaĹ‚u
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
                    t.accepted_by,

                    creator.first_name || ' ' || creator.last_name
                        AS creator_name,

                    accepter.first_name || ' ' || accepter.last_name
                        AS accepted_by_name,

                    COALESCE(
                        (
                            SELECT STRING_AGG(
                                DISTINCT r.code,
                                ',' ORDER BY r.code
                            )
                            FROM task_target_roles tr
                            JOIN roles r
                              ON r.id = tr.role_id
                            WHERE tr.task_id = t.id
                        ),
                        ''
                    ) AS target_roles

                FROM tasks t

                JOIN users creator
                  ON creator.id = t.created_by

                LEFT JOIN users accepter
                  ON accepter.id = t.accepted_by

                WHERE t.hospital_id = ?
                  AND EXISTS (
                      SELECT 1
                      FROM staff_assignments sa

                      JOIN roles staff_role
                        ON staff_role.id = sa.role_id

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

                                JOIN roles target_role
                                  ON target_role.id = tr.role_id

                                WHERE sw.staff_assignment_id = sa.id
                                  AND sw.hospital_id = t.hospital_id
                                  AND sw.ward_id = t.target_ward_id

                                  AND (
                                      staff_role.id = target_role.id

                                      OR (
                                          staff_role.code = 'HEAD_DOCTOR'
                                          AND target_role.code = 'DOCTOR'
                                      )
                                  )
                            )
                        )
                  )

                ORDER BY t.created_at DESC, t.id DESC
                """,
                (rs, rowNum) -> {

                    String targetRoles = rs.getString("target_roles");

                    return new TaskSummary(
                            rs.getLong("id"),
                            rs.getObject("hospital_stay_id", Long.class),
                            rs.getLong("target_ward_id"),
                            rs.getString("title"),
                            rs.getString("description"),
                            rs.getString("status"),
                            rs.getLong("created_by"),
                            rs.getObject("completed_by", Long.class),
                            rs.getObject("accepted_by", Long.class),
                            rs.getString("creator_name"),
                            rs.getString("accepted_by_name"),
                            targetRoles.isBlank()
                                    ? List.of()
                                    : Arrays.asList(targetRoles.split(","))
                    );
                },
                hospitalId,
                userId,
                userId
        );
    }

    // Dane pojedynczego wpisu historii zwracane do React
    public record TaskHistoryEntry(
            String action,
            String changedAt,
            Long changedBy,
            String actorName,
            String actorRole,
            String wardName
    ) {}

    // Pobranie poĹ‚Ä…czonej historii statusĂłw i edycji zadania .Odczytuje task_status_history,
    //task_change_history oraz usersDostÄ™p ma autor zadania lub uprawniony odbiorca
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
                    "Brak dostÄ™pu do historii zadania"
            );
        }

        return jdbc.query(
                """
                SELECT
                    h.action,
                    h.changed_at,
                    h.changed_by,

                    u.first_name || ' ' || u.last_name
                        AS actor_name,

                    h.actor_role_code,
                    h.event_ward_name

                FROM (
                    SELECT
                        status AS action,
                        changed_at,
                        changed_by,
                        actor_role_code,
                        event_ward_name
                    FROM task_status_history
                    WHERE task_id = ?

                    UNION ALL

                    SELECT
                        action,
                        changed_at,
                        changed_by,
                        actor_role_code,
                        event_ward_name
                    FROM task_change_history
                    WHERE task_id = ?
                ) h

                JOIN users u
                  ON u.id = h.changed_by

                ORDER BY h.changed_at, h.action
                """,
                (rs, rowNum) -> new TaskHistoryEntry(
                        rs.getString("action"),
                        rs.getObject(
                                "changed_at",
                                OffsetDateTime.class
                        ).toString(),
                        rs.getLong("changed_by"),
                        rs.getString("actor_name"),
                        rs.getString("actor_role_code"),
                        rs.getString("event_ward_name")
                ),
                taskId,
                taskId
        );
    }
}
