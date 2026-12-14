import { useEffect, useState } from 'react'
import TaskForm from './TaskForm'
import './TaskPanel.css'
import { apiRequest } from '../api/request'

const statusLabels = {
  OPEN: 'Nowe',
  IN_PROGRESS: 'W trakcie',
  COMPLETED: 'Wykonane',
  CANCELLED: 'Anulowane',
  EDITED: 'Edycja'
}

export default function TaskList({
  hospitalId,
  userId,
  role
}) {
  const [tasks, setTasks] = useState([])
  const [wards, setWards] = useState([])
  const [filterWardId, setFilterWardId] = useState('')

  const [loading, setLoading] = useState(true)
  const [busyId, setBusyId] = useState(null)

  const [editingId, setEditingId] = useState(null)
  const [historyId, setHistoryId] = useState(null)
  const [history, setHistory] = useState([])

  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  async function reload() {
    const data = await apiRequest(
      `/api/hospitals/${hospitalId}/tasks`
    )

    if (!Array.isArray(data)) {
      throw new Error('Nieprawidłowa lista zadań.')
    }

    setTasks(data)
  }

  useEffect(() => {
    if (!hospitalId) {
      setTasks([])
      setLoading(false)
      return
    }

    let active = true

    setTasks([])
    setWards([])
    setFilterWardId('')
    setLoading(true)
    setError('')

    Promise.all([
      apiRequest(`/api/hospitals/${hospitalId}/tasks`),
      apiRequest(`/api/hospitals/${hospitalId}/wards`)
    ])
      .then(([taskData, wardData]) => {
        if (!active) {
          return
        }

        if (!Array.isArray(taskData) || !Array.isArray(wardData)) {
          throw new Error('Nieprawidłowa odpowiedź API.')
        }

        setTasks(taskData)
        setWards(wardData)
      })
      .catch(err => {
        if (active) {
          setError(err.message)
        }
      })
      .finally(() => {
        if (active) {
          setLoading(false)
        }
      })

    return () => {
      active = false
    }
  }, [hospitalId])

  async function perform(taskId, action, successText) {
    setBusyId(taskId)
    setError('')
    setNotice('')

    try {
      await apiRequest(
        `/api/hospitals/${hospitalId}/tasks/${taskId}/${action}`,
        {
          method: 'POST'
        }
      )

      await reload()

      setHistoryId(null)
      setNotice(successText)

    } catch (err) {
      setError(err.message)
    } finally {
      setBusyId(null)
    }
  }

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

  async function savedEdit() {
    setEditingId(null)
    setError('')

    try {
      await reload()

      setHistoryId(null)
      setNotice('Zapisano zmiany zadania.')

    } catch (err) {
      setError(err.message)
    }
  }

  if (!hospitalId) {
    return <p>Nie masz przypisanego szpitala.</p>
  }

  const staffRole = [
    'DOCTOR',
    'HEAD_DOCTOR',
    'NURSE',
    'TECHNICIAN'
  ].includes(role)

  const visibleTasks = filterWardId
    ? tasks.filter(
        task => String(task.targetWardId) === filterWardId
      )
    : tasks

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

      {!loading && visibleTasks.length === 0 && (
        <p>Brak zadań.</p>
      )}

      {!loading && visibleTasks.map(task => {

        const mine =
          userId != null &&
          Number(task.createdBy) === Number(userId)

        const acceptedByMe =
          userId != null &&
          Number(task.acceptedBy) === Number(userId)

        const canManage =
          mine &&
          ['DOCTOR', 'HEAD_DOCTOR', 'NURSE'].includes(role)

        const wardName = wards.find(
          ward =>
            Number(ward.id) === Number(task.targetWardId)
        )?.name

        const busy = busyId !== null

        return (
          <article className="task-card" key={task.id}>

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
                      if (window.confirm('Anulować to zadanie?')) {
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

              {task.status === 'OPEN' && staffRole && (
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

              {task.status === 'IN_PROGRESS' && acceptedByMe && (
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
                      <li key={`${entry.changedAt}-${index}`}>

                        {statusLabels[entry.action] ?? entry.action}

                        {' — '}

                        {new Date(
                          entry.changedAt
                        ).toLocaleString('pl-PL')}

                        {' — użytkownik #'}

                        {entry.changedBy}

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