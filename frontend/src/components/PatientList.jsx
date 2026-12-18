
import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'
import PatientDetails from './PatientDetails'

// Nazwy statusów pacjenta
const statusLabels = {
  ON_WARD: 'Na oddziale',
  IN_TRANSPORT: 'W transporcie',
  ON_EXAMINATION: 'Na badaniu',
  DISCHARGED: 'Wypisany'
}

// Lista pacjentów dostępnych pracownikowi
export default function PatientList({ hospitalId, role }) {

  const [patients, setPatients] = useState([])
  const [search, setSearch] = useState('')
  const [selectedPatientId, setSelectedPatientId] = useState(null)

  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  // Pobranie pacjentów z backendu
  useEffect(() => {

    const controller = new AbortController()

    setPatients([])
    setSelectedPatientId(null)
    setSearch('')
    setError('')

    if (!hospitalId) {
      setLoading(false)
      return () => controller.abort()
    }

    setLoading(true)

    apiRequest(`/api/hospitals/${hospitalId}/patients`, {
      signal: controller.signal
    })
      .then(data => {

        if (!Array.isArray(data)) {
          throw new Error('Nieprawidłowa lista pacjentów.')
        }

        if (!controller.signal.aborted) {
          setPatients(data)
        }
      })
      .catch(err => {

        if (err.name !== 'AbortError' && !controller.signal.aborted) {
          setError(err.message)
        }
      })
      .finally(() => {

        if (!controller.signal.aborted) {
          setLoading(false)
        }
      })

    return () => controller.abort()

  }, [hospitalId])

  // Wyszukiwanie pacjentów
  const filteredPatients = patients.filter(patient => {

    const fullName =
      `${patient.firstName} ${patient.lastName}`
        .toLowerCase()
        .replace(/\s+/g, ' ')
        .trim()

    const query = search
      .toLowerCase()
      .replace(/\s+/g, ' ')
      .trim()

    return fullName.includes(query)
      || String(patient.id).includes(query)
  })

  // Wyświetlenie szczegółów pacjenta
  if (selectedPatientId !== null) {

    return (
      <PatientDetails
        key={`${hospitalId}-${selectedPatientId}`}
        hospitalId={hospitalId}
        patientId={selectedPatientId}
        role={role}
        onBack={() => setSelectedPatientId(null)}
      />
    )
  }

  return (
    <section className="tasks-section">

      <div className="tasks-heading">
        <h3>Pacjenci</h3>
      </div>

      <p>
        Lista aktualnie hospitalizowanych pacjentów,
        do których masz dostęp.
      </p>

      <label htmlFor="patient-search">
        Wyszukaj pacjenta
      </label>

      <input
        id="patient-search"
        type="search"
        placeholder="Imię, nazwisko lub ID pacjenta"
        value={search}
        onChange={event => setSearch(event.target.value)}
      />

      {loading && (
        <p>Ładowanie pacjentów...</p>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      {!loading && !error && patients.length === 0 && (
        <p>Brak aktualnie hospitalizowanych pacjentów.</p>
      )}

      {!loading && !error &&
        patients.length > 0 &&
        filteredPatients.length === 0 && (
          <p>Nie znaleziono pasujących pacjentów.</p>
        )
      }

      {!loading && !error && filteredPatients.map(patient => (

        <article
          className="task-card"
          key={`${patient.id}-${patient.stayId}`}
        >

          <h4>
            {patient.firstName} {patient.lastName}
          </h4>

          <p>
            <strong>ID pacjenta:</strong>{' '}
            {patient.id}
          </p>

          <p>
            <strong>Oddział prowadzący:</strong>{' '}
            {patient.homeWardName}
          </p>

          <p>
            <strong>Aktualna lokalizacja:</strong>{' '}
            {patient.currentWardName ?? 'Poza oddziałem'}
          </p>

          <p>
            <strong>Status:</strong>{' '}
            {statusLabels[patient.currentStatus]
              ?? patient.currentStatus}
          </p>

          <div className="task-actions">

            <button
              type="button"
              onClick={() => setSelectedPatientId(patient.id)}
            >
              Szczegóły pacjenta
            </button>

          </div>

        </article>

      ))}

    </section>
  )
}
