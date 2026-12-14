import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'

// Role wykonawców
const availableRoles = [
  { code: 'DOCTOR', label: 'Lekarz' },
  { code: 'HEAD_DOCTOR', label: 'Ordynator' },
  { code: 'NURSE', label: 'Pielęgniarka' },
  { code: 'TECHNICIAN', label: 'Technik' }
]

// Formularz tworzenia i edycji zadań
export default function TaskForm({
  hospitalId,
  task = null,
  onSaved,
  onCancel
}) {
  const editing = task !== null

  // Dane formularza
  const [title, setTitle] = useState(task?.title ?? '')
  const [description, setDescription] = useState(
    task?.description ?? ''
  )
  const [wardId, setWardId] = useState(
    String(task?.targetWardId ?? '')
  )

  const [hospitalStayId, setHospitalStayId] = useState(
    String(task?.hospitalStayId ?? '')
  )

  const [targetRoles, setTargetRoles] = useState(['NURSE'])

  // Dane z backendu
  const [wards, setWards] = useState([])
  const [patients, setPatients] = useState([])

  const [loadingData, setLoadingData] = useState(true)
  const [saving, setSaving] = useState(false)
  const [error, setError] = useState('')

  // Pobranie oddziałów i pacjentów
  useEffect(() => {
    if (!hospitalId) {
      setWards([])
      setPatients([])
      setLoadingData(false)
      return
    }

    const controller = new AbortController()

    setLoadingData(true)
    setError('')

    const requests = [
      apiRequest(`/api/hospitals/${hospitalId}/wards`, {
        signal: controller.signal
      })
    ]

    // Pacjenta wybieramy tylko przy tworzeniu zadania
    if (!editing) {
      requests.push(
        apiRequest(`/api/hospitals/${hospitalId}/patients`, {
          signal: controller.signal
        })
      )
    }

    Promise.all(requests)
      .then(([wardData, patientData = []]) => {
        if (controller.signal.aborted) {
          return
        }

        if (
          !Array.isArray(wardData) ||
          !Array.isArray(patientData)
        ) {
          throw new Error('Nieprawidłowa odpowiedź API.')
        }

        setWards(wardData)
        setPatients(patientData)
      })
      .catch(err => {
        if (
          err.name !== 'AbortError' &&
          !controller.signal.aborted
        ) {
          setError(err.message)
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setLoadingData(false)
        }
      })

    return () => controller.abort()
  }, [hospitalId, editing])

  // Wybór ról wykonawców
  function toggleRole(roleCode) {
    setTargetRoles(current =>
      current.includes(roleCode)
        ? current.filter(code => code !== roleCode)
        : [...current, roleCode]
    )
  }

  // Zapis zadania
  async function handleSubmit(event) {
    event.preventDefault()

    if (!wardId || !title.trim()) {
      setError('Uzupełnij wymagane pola.')
      return
    }

    if (!editing && targetRoles.length === 0) {
      setError('Wybierz przynajmniej jedną rolę wykonawcy.')
      return
    }

    setError('')
    setSaving(true)

    try {
      const body = {
        title: title.trim(),
        description: description.trim(),
        targetWardId: Number(wardId)
      }

      if (!editing) {
        body.hospitalStayId = hospitalStayId
          ? Number(hospitalStayId)
          : null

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
      setSaving(false)
    }
  }

  return (
    <form className="task-form" onSubmit={handleSubmit}>

      <h3>
        {editing ? 'Edytuj zadanie' : 'Dodaj zadanie'}
      </h3>

      <label htmlFor="task-title">
        Tytuł zadania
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
        disabled={loadingData}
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

      {!editing && (
        <>
          <label htmlFor="task-patient">
            Pacjent
          </label>

          <select
            id="task-patient"
            value={hospitalStayId}
            onChange={event =>
              setHospitalStayId(event.target.value)
            }
            disabled={loadingData}
          >
            <option value="">
              Brak pacjenta — zadanie oddziałowe
            </option>

            {patients.map(patient => (
              <option
                key={patient.stayId}
                value={patient.stayId}
              >
                {patient.firstName} {patient.lastName}
                {' — '}
                {patient.homeWardName}
                {' (pobyt #'}
                {patient.stayId}
                {')'}
              </option>
            ))}
          </select>

          <p>
            Wybierz pacjenta, jeśli zadanie dotyczy
            jego konkretnej hospitalizacji.
          </p>
        </>
      )}

      <label htmlFor="task-description">
        Opis
      </label>

      <textarea
        id="task-description"
        rows={4}
        value={description}
        onChange={event =>
          setDescription(event.target.value)
        }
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

      {loadingData && (
        <p>Ładowanie danych formularza...</p>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      <button
        type="submit"
        disabled={
          saving ||
          loadingData ||
          !wardId ||
          !title.trim() ||
          (!editing && targetRoles.length === 0)
        }
      >
        {saving
          ? 'Zapisywanie...'
          : editing
            ? 'Zapisz zmiany'
            : 'Dodaj zadanie'}
      </button>

      {onCancel && (
        <button
          type="button"
          disabled={saving}
          onClick={onCancel}
        >
          Zamknij
        </button>
      )}

    </form>
  )
}