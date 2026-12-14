import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'

// Role, do których można skierować zadanie
const availableRoles = [
  { code: 'DOCTOR', label: 'Lekarz' },
  { code: 'HEAD_DOCTOR', label: 'Ordynator' },
  { code: 'NURSE', label: 'Pielęgniarka' },
  { code: 'TECHNICIAN', label: 'Technik' }
]

// Formularz obsługujący tworzenie i edycję zadań
export default function TaskForm({
  hospitalId,
  task = null,
  onSaved,
  onCancel
}) {
  const editing = task !== null

  // Przechowywanie danych formularza w stanie React
  const [title, setTitle] = useState(task?.title ?? '')
  const [description, setDescription] = useState(
    task?.description ?? ''
  )
  const [wardId, setWardId] = useState(
    String(task?.targetWardId ?? '')
  )
  const [targetRoles, setTargetRoles] = useState(['NURSE'])

  const [wards, setWards] = useState([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  // Pobranie oddziałów szpitala przez istniejący endpoint API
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

  // Dodanie lub usunięcie roli z listy odbiorców zadania
  function toggleRole(roleCode) {
    setTargetRoles(current =>
      current.includes(roleCode)
        ? current.filter(code => code !== roleCode)
        : [...current, roleCode]
    )
  }

  // Wysłanie nowego lub edytowanego zadania do TaskController apiRequest obsługuje CSRF i komunikację z backendem
  async function handleSubmit(event) {
    event.preventDefault()

    if (!editing && targetRoles.length === 0) {
      setError('Wybierz przynajmniej jedną rolę odbiorcy.')
      return
    }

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
        body.targetRoles = targetRoles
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
        <fieldset
          style={{
            border: '1px solid #dce3e9',
            borderRadius: '8px',
            padding: '12px',
            marginBottom: '20px'
          }}
        >
          <legend>
            Kto może wykonać zadanie?
          </legend>

          <p>
            Możesz wybrać kilka grup pracowników.
          </p>

          {availableRoles.map(role => (
            <label
              key={role.code}
              style={{
                display: 'flex',
                alignItems: 'center',
                gap: '10px',
                marginBottom: '10px',
                cursor: 'pointer'
              }}
            >
              <input
                type="checkbox"
                checked={targetRoles.includes(role.code)}
                onChange={() => toggleRole(role.code)}
                style={{
                  width: 'auto',
                  margin: 0
                }}
              />

              {role.label}
            </label>
          ))}
        </fieldset>
      )}

      <button
        type="submit"
        disabled={
          loading ||
          !wardId ||
          !title.trim() ||
          (!editing && targetRoles.length === 0)
        }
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