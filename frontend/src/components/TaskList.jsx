import { useEffect, useState } from 'react'
import TaskForm from './TaskForm'
import { apiRequest } from '../api/request'
import './TaskPanel.css'

// Nazwy statusów
const statusLabels = {
  OPEN: 'Nowe',
  IN_PROGRESS: 'W trakcie',
  COMPLETED: 'Wykonane',
  CANCELLED: 'Anulowane',
  EDITED: 'Edycja'
}

// Nazwy ról
const roleLabels = {
  DOCTOR: 'Lekarz',
  HEAD_DOCTOR: 'Ordynator',
  NURSE: 'Pielęgniarka',
  TECHNICIAN: 'Technik',
  ADMIN: 'Administrator'
}

// Lista zadań pracownika
export default function TaskList({
  hospitalId,
  userId,
  role
}) {
  const [tasks, setTasks] = useState([])
  const [wards, setWards] = useState([])
  const [patients, setPatients] = useState([])

  const [filterWardId, setFilterWardId] = useState('')

  const [loading, setLoading] = useState(true)
  const [busyId, setBusyId] = useState(null)

  const [editingId, setEditingId] = useState(null)
  const [historyId, setHistoryId] = useState(null)
  const [history, setHistory] = useState([])

  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  // Role mogące korzystać z listy pacjentów
  const canReadPatients = [
    'DOCTOR',
    'HEAD_DOCTOR',
    'NURSE',
    'ADMIN'
  ].includes(role)

  // Odświeżenie listy zadań
  async function reload() {
    const data = await apiRequest(
      `/api/hospitals/${hospitalId}/tasks`
    )

    if (!Array.isArray(data)) {
      throw new Error('Nieprawidłowa lista zadań.')
    }

    setTasks(data)
  }

  // Pobranie zadań, oddziałów i dostępnych pacjentów
  useEffect(() => {
    if (!hospitalId) {
      setTasks([])
      setWards([])
      setPatients([])
      setLoading(false)
      return
    }

    const controller = new AbortController()

    setTasks([])
    setWards([])
    setPatients([])
    setFilterWardId('')
    setEditingId(null)
    setHistoryId(null)
    setHistory([])
    setLoading(true)
    setError('')
    setNotice('')

    async function loadData() {
      try {
        const [taskData, wardData] = await Promise.all([
          apiRequest(
            `/api/hospitals/${hospitalId}/tasks`,
            { signal: controller.signal }
          ),
          apiRequest(
            `/api/hospitals/${hospitalId}/wards`,
            { signal: controller.signal }
          )
        ])

        if (
          !Array.isArray(taskData) ||
          !Array.isArray(wardData)
        ) {
          throw new Error('Nieprawidłowa odpowiedź API.')
        }

        if (!controller.signal.aborted) {
          setTasks(taskData)
          setWards(wardData)
        }

        // Dane pacjentów pobieramy tylko dla uprawnionych ról
        if (canReadPatients) {
          try {
            const patientData = await apiRequest(
              `/api/hospitals/${hospitalId}/patients`,
              { signal: controller.signal }
            )

            if (!Array.isArray(patientData)) {
              throw new Error('Nieprawidłowa lista pacjentów.')
            }

            if (!controller.signal.aborted) {
              setPatients(patientData)
            }
          } catch (err) {
            if (
              err.name !== 'AbortError' &&
              !controller.signal.aborted
            ) {
              // Lista zadań działa również bez danych pacjentów
              setPatients([])
            }
          }
        }
      } catch (err) {
        if (
          err.name !== 'AbortError' &&
          !controller.signal.aborted
        ) {
          setError(err.message)
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false)
        }
      }
    }

    loadData()

    return () => controller.abort()
  }, [hospitalId, canReadPatients])

  // Powiązanie hospitalizacji z dostępnym pacjentem
  const patientsByStayId = new Map(
    patients.map(patient => [
      Number(patient.stayId),
      patient
    ])
  )

  if (!hospitalId) {
    return <p>Nie masz przypisanego szpitala.</p>
  }

  // Filtrowanie po oddziale
  const visibleTasks = filterWardId
    ? tasks.filter(
        task =>
          String(task.targetWardId) === filterWardId
      )
    : tasks

  // Przyjęcie, wykonanie lub anulowanie
  async function perform(taskId, action, successText) {
    setBusyId(taskId)
    setError('')
    setNotice('')

    try {
      await apiRequest(
        `/api/hospitals/${hospitalId}/tasks/${taskId}/${action}`,
        { method: 'POST' }
      )

      await reload()

      setHistoryId(null)
      setHistory([])
      setNotice(successText)
    } catch (err) {
      setError(err.message)
    } finally {
      setBusyId(null)
    }
  }

  // Pobranie historii zadania
  async function showHistory(taskId) {
    if (historyId === taskId) {
      setHistoryId(null)
      return
    }

    setError('')

    try {
      const entries = await apiRequest(
        `/api/hospitals/${hospitalId}/tasks/${taskId}/history`
      )

      setHistory(Array.isArray(entries) ? entries : [])
      setHistoryId(taskId)
    } catch (err) {
      setError(err.message)
    }
  }

  // Odświeżenie po edycji
  async function savedEdit() {
    setEditingId(null)
    setError('')

    try {
      await reload()

      setHistoryId(null)
      setHistory([])
      setNotice('Zapisano zmiany zadania.')
    } catch (err) {
      setError(err.message)
    }
  }

  return (
    <section className="task-list">

      <label htmlFor="task-ward-filter">
        Filtr oddziału
      </label>

      <select
        id="task-ward-filter"
        value={filterWardId}
        onChange={event =>
          setFilterWardId(event.target.value)
        }
      >
        <option value="">
          Wszystkie dostępne oddziały
        </option>

        {wards.map(ward => (
          <option key={ward.id} value={ward.id}>
            {ward.name}
          </option>
        ))}
      </select>

      {loading && (
        <p>Ładowanie zadań...</p>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      {notice && (
        <p className="task-success" role="status">
          {notice}
        </p>
      )}

      {!loading && !error && visibleTasks.length === 0 && (
        <p>Brak zadań.</p>
      )}

      {!loading && visibleTasks.map(task => {

        // Sprawdzenie autora
        const mine =
          userId != null &&
          Number(task.createdBy) === Number(userId)

        // Sprawdzenie wykonawcy
        const acceptedByMe =
          userId != null &&
          Number(task.acceptedBy) === Number(userId)

        // Uprawnienia do edycji
        const canManage =
          mine &&
          ['DOCTOR', 'HEAD_DOCTOR', 'NURSE'].includes(role)

        // Uprawnienia do przyjęcia
        const canAccept =
          task.status === 'OPEN' &&
          (
            task.targetRoles?.includes(role) ||
            (
              role === 'HEAD_DOCTOR' &&
              task.targetRoles?.includes('DOCTOR')
            )
          )

        const wardName = wards.find(
          ward =>
            Number(ward.id) === Number(task.targetWardId)
        )?.name

        // Pacjent powiązany z hospitalizacją
        const patient = task.hospitalStayId != null
          ? patientsByStayId.get(Number(task.hospitalStayId))
          : null

        const busy = busyId !== null

        return (
          <article
            className="task-card"
            key={task.id}
          >

            <h4>
              {task.title ?? `Zadanie ${task.id}`}
            </h4>

            <p>
              <strong>Status:</strong>{' '}
              {statusLabels[task.status] ?? task.status}
            </p>

            <p>
              <strong>Oddział:</strong>{' '}
              {wardName ?? `#${task.targetWardId}`}
            </p>

            {task.hospitalStayId != null && (
              <p>
                <strong>Pacjent:</strong>{' '}
                {patient
                  ? `${patient.firstName} ${patient.lastName}`
                  : `Hospitalizacja #${task.hospitalStayId}`}
              </p>
            )}

            <p>
              <strong>Przeznaczone dla:</strong>{' '}
              {task.targetRoles?.length
                ? task.targetRoles.map(
                    targetRole =>
                      roleLabels[targetRole] ?? targetRole
                  ).join(', ')
                : 'Nie określono'}
            </p>

            <p>
              <strong>Zlecił:</strong>{' '}
              {task.creatorName ??
                `Użytkownik #${task.createdBy}`}
            </p>

            {task.acceptedBy != null && (
              <p>
                <strong>Przyjął:</strong>{' '}
                {task.acceptedByName ??
                  `Użytkownik #${task.acceptedBy}`}
              </p>
            )}

            {task.description && (
              <p>{task.description}</p>
            )}

            <div className="task-actions">

              {task.status === 'OPEN' && canManage && (
                <>
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => setEditingId(task.id)}
                  >
                    Edytuj
                  </button>

                  <button
                    type="button"
                    disabled={busy}
                    onClick={() => {
                      if (
                        window.confirm('Anulować to zadanie?')
                      ) {
                        perform(
                          task.id,
                          'cancel',
                          'Zadanie anulowane.'
                        )
                      }
                    }}
                  >
                    Anuluj
                  </button>
                </>
              )}

              {canAccept && (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() =>
                    perform(
                      task.id,
                      'accept',
                      'Zadanie przyjęte.'
                    )
                  }
                >
                  Przyjmij
                </button>
              )}

              {task.status === 'IN_PROGRESS' &&
                acceptedByMe && (
                  <button
                    type="button"
                    disabled={busy}
                    onClick={() =>
                      perform(
                        task.id,
                        'complete',
                        'Zadanie wykonane.'
                      )
                    }
                  >
                    Wykonano
                  </button>
                )}

              <button
                type="button"
                disabled={busy}
                onClick={() => showHistory(task.id)}
              >
                {historyId === task.id
                  ? 'Ukryj historię'
                  : 'Historia'}
              </button>

            </div>

            {editingId === task.id && (
              <TaskForm
                key={task.id}
                hospitalId={hospitalId}
                task={task}
                onSaved={savedEdit}
                onCancel={() => setEditingId(null)}
              />
            )}

            {historyId === task.id && (
              <div className="task-history">

                <h5>Historia zadania</h5>

                {history.length === 0 ? (
                  <p>Brak wpisów.</p>
                ) : (
                  <ul>
                    {history.map((entry, index) => (
                      <li
                        key={`${entry.changedAt}-${index}`}
                      >

                        <strong>
                          {statusLabels[entry.action] ??
                            entry.action}
                        </strong>

                        {' — '}

                        {new Date(
                          entry.changedAt
                        ).toLocaleString('pl-PL')}

                        <div className="task-history-actor">

                          {entry.actorRole
                            ? `${
                                roleLabels[entry.actorRole] ??
                                entry.actorRole
                              } `
                            : ''}

                          {entry.actorName ??
                            `Użytkownik #${entry.changedBy}`}

                          {entry.wardName && (
                            <span>
                              {' — '}
                              {entry.wardName}
                            </span>
                          )}

                        </div>

                      </li>
                    ))}
                  </ul>
                )}

              </div>
            )}

          </article>
        )
      })}

    </section>
  )
}