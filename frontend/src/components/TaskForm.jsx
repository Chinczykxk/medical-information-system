import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'

// Ten sam formularz obsługuje tworzenie i edycję.
export default function TaskForm({
  hospitalId,
  task = null,
  onSaved,
  onCancel
}) {
  const editing = task !== null

  const [title, setTitle] = useState(task?.title ?? '')
  const [description, setDescription] = useState(task?.description ?? '')
  const [wardId, setWardId] = useState(
    String(task?.targetWardId ?? '')
  )

  const [role, setRole] = useState('NURSE')
  const [wards, setWards] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  useEffect(() => {
    const controller = new AbortController()

    apiRequest(`/api/hospitals/${hospitalId}/wards`, {
      signal: controller.signal
    })
      .then(data => {
        if (!Array.isArray(data)) {
          throw new Error('Nieprawidłowa lista oddziałów.')
        }

        setWards(data)
      })
      .catch(err => {
        if (err.name !== 'AbortError') {
          setError(err.message)
        }
      })

    return () => controller.abort()
  }, [hospitalId])

  async function handleSubmit(event) {
    event.preventDefault()

    setError('')
    setLoading(true)

    try {
      const body = {
        title: title.trim(),
        description: description.trim(),
        targetWardId: Number(wardId)
      }

      if (!editing) {
        body.hospitalStayId = null
        body.targetRoles = [role]
      }

      const url = editing
        ? `/api/hospitals/${hospitalId}/tasks/${task.id}`
        : `/api/hospitals/${hospitalId}/tasks`

      await apiRequest(url, {
        method: editing ? 'PUT' : 'POST',
        body
      })

      onSaved()

    } catch (err) {
      setError(err.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <form className="task-form" onSubmit={handleSubmit}>
      <h3>
        {editing ? 'Edytuj zadanie' : 'Dodaj zadanie'}
      </h3>

      <label htmlFor="task-title">
        Tytuł
      </label>

      <input
        id="task-title"
        value={title}
        onChange={event => setTitle(event.target.value)}
        maxLength={100}
        required
      />

      <label htmlFor="task-ward">
        Oddział docelowy
      </label>

      <select
        id="task-ward"
        value={wardId}
        onChange={event => setWardId(event.target.value)}
        required
      >
        <option value="">
          Wybierz oddział
        </option>

        {wards.map(ward => (
          <option key={ward.id} value={ward.id}>
            {ward.name}
          </option>
        ))}
      </select>

      <label htmlFor="task-description">
        Opis
      </label>

      <textarea
        id="task-description"
        rows={4}
        value={description}
        onChange={event => setDescription(event.target.value)}
      />

      {!editing && (
        <>
          <label htmlFor="task-role">
            Kto może wykonać zadanie?
          </label>

          <select
            id="task-role"
            value={role}
            onChange={event => setRole(event.target.value)}
          >
            <option value="NURSE">
              Pielęgniarka
            </option>

            <option value="DOCTOR">
              Lekarz
            </option>

            <option value="TECHNICIAN">
              Technik
            </option>
          </select>
        </>
      )}

      <button
        type="submit"
        disabled={loading || !wardId || !title.trim()}
      >
        {loading
          ? 'Zapisywanie...'
          : editing
            ? 'Zapisz zmiany'
            : 'Dodaj zadanie'}
      </button>

      {onCancel && (
        <button
          type="button"
          disabled={loading}
          onClick={onCancel}
        >
          Zamknij
        </button>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}
    </form>
  )
}