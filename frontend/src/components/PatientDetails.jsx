import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'

// Nazwy statusów hospitalizacji
const statusLabels = {
  ON_WARD: 'Na oddziale',
  IN_TRANSPORT: 'W transporcie',
  ON_EXAMINATION: 'Na badaniu',
  DISCHARGED: 'Wypisany'
}

// Formatowanie daty
function formatDate(value) {

  if (!value) {
    return 'Brak'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return 'Nieprawidłowa data'
  }

  return date.toLocaleString('pl-PL')
}

// Karta pacjenta i historia jego hospitalizacji
export default function PatientDetails({
  hospitalId,
  patientId,
  onBack
}) {

  const [patient, setPatient] = useState(null)
  const [stays, setStays] = useState([])

  const [selectedStayId, setSelectedStayId] = useState(null)
  const [locations, setLocations] = useState([])

  const [loading, setLoading] = useState(true)
  const [locationsLoading, setLocationsLoading] = useState(false)

  const [error, setError] = useState('')
  const [locationsError, setLocationsError] = useState('')

  // Pobranie danych pacjenta i jego hospitalizacji
  useEffect(() => {

    const controller = new AbortController()

    setPatient(null)
    setStays([])
    setSelectedStayId(null)
    setLocations([])
    setError('')
    setLoading(true)

    Promise.all([

      apiRequest(
        `/api/hospitals/${hospitalId}/patients/${patientId}`,
        { signal: controller.signal }
      ),

      apiRequest(
        `/api/hospitals/${hospitalId}/stays?patientId=${patientId}`,
        { signal: controller.signal }
      )

    ])
      .then(([patientData, stayData]) => {

        if (controller.signal.aborted) {
          return
        }

        if (!patientData || !Array.isArray(stayData)) {
          throw new Error('Nieprawidłowa odpowiedź API.')
        }

        setPatient(patientData)
        setStays(stayData)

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

  }, [hospitalId, patientId])

  // Pobranie historii lokalizacji wybranej hospitalizacji
  useEffect(() => {

    if (selectedStayId === null) {
      setLocations([])
      setLocationsError('')
      setLocationsLoading(false)
      return
    }

    const controller = new AbortController()

    setLocations([])
    setLocationsError('')
    setLocationsLoading(true)

    apiRequest(
      `/api/hospitals/${hospitalId}/stays/${selectedStayId}/locations`,
      { signal: controller.signal }
    )
      .then(data => {

        if (!Array.isArray(data)) {
          throw new Error('Nieprawidłowa historia lokalizacji.')
        }

        if (!controller.signal.aborted) {
          setLocations(data)
        }

      })
      .catch(err => {

        if (err.name !== 'AbortError' && !controller.signal.aborted) {
          setLocationsError(err.message)
        }

      })
      .finally(() => {

        if (!controller.signal.aborted) {
          setLocationsLoading(false)
        }

      })

    return () => controller.abort()

  }, [hospitalId, selectedStayId])

  // Otwarcie lub zamknięcie historii lokalizacji
  function toggleLocations(stayId) {

    setSelectedStayId(current =>
      current === stayId ? null : stayId
    )
  }

  return (
    <section className="tasks-section">

      <div className="tasks-heading">

        <h3>Karta pacjenta</h3>

        <button
          type="button"
          className="task-add-button"
          onClick={onBack}
        >
          Wróć do listy
        </button>

      </div>

      {loading && (
        <p>Ładowanie danych pacjenta...</p>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      {!loading && !error && patient && (

        <>
          <article className="task-card">

            <h4>
              {patient.firstName} {patient.lastName}
            </h4>

            <p>
              <strong>ID pacjenta:</strong>{' '}
              {patient.id}
            </p>

            <p>
              <strong>Data urodzenia:</strong>{' '}
              {patient.dateOfBirth ?? 'Brak'}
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
              <strong>Aktualny status:</strong>{' '}
              {statusLabels[patient.currentStatus]
                ?? patient.currentStatus}
            </p>

            {patient.currentLocationNote && (

              <p>
                <strong>Informacja o lokalizacji:</strong>{' '}
                {patient.currentLocationNote}
              </p>

            )}

          </article>

          <h3>Historia hospitalizacji</h3>

          <p>
            Wyświetlane są wyłącznie hospitalizacje,
            do których masz uprawnienia w wybranym szpitalu.
          </p>

          {stays.length === 0 && (
            <p>Brak dostępnej historii hospitalizacji.</p>
          )}

          {stays.map(stay => (

            <article
              className="task-card"
              key={stay.id}
            >

              <h4>
                Hospitalizacja #{stay.id}
              </h4>

              <p>
                <strong>Szpital:</strong>{' '}
                {stay.hospitalName}
              </p>

              <p>
                <strong>Oddział prowadzący:</strong>{' '}
                {stay.homeWardName}
              </p>

              <p>
                <strong>Aktualna lokalizacja:</strong>{' '}
                {stay.currentWardName ?? 'Poza oddziałem'}
              </p>

              <p>
                <strong>Status:</strong>{' '}
                {statusLabels[stay.currentStatus]
                  ?? stay.currentStatus}
              </p>

              <p>
                <strong>Data przyjęcia:</strong>{' '}
                {formatDate(stay.admittedAt)}
              </p>

              <p>
                <strong>Data wypisu:</strong>{' '}
                {stay.dischargedAt
                  ? formatDate(stay.dischargedAt)
                  : 'Pacjent nie został wypisany'}
              </p>

              {stay.currentLocationNote && (

                <p>
                  <strong>Informacja o lokalizacji:</strong>{' '}
                  {stay.currentLocationNote}
                </p>

              )}

              <div className="task-actions">

                <button
                  type="button"
                  onClick={() => toggleLocations(stay.id)}
                >
                  {selectedStayId === stay.id
                    ? 'Ukryj historię lokalizacji'
                    : 'Historia lokalizacji'}
                </button>

              </div>

              {selectedStayId === stay.id && (

                <section className="task-history">

                  <h4>Historia lokalizacji</h4>

                  {locationsLoading && (
                    <p>Ładowanie historii...</p>
                  )}

                  {locationsError && (
                    <p className="error" role="alert">
                      {locationsError}
                    </p>
                  )}

                  {!locationsLoading &&
                    !locationsError &&
                    locations.length === 0 && (

                      <p>Brak wpisów historii lokalizacji.</p>

                    )
                  }

                  {!locationsLoading &&
                    !locationsError &&
                    locations.length > 0 && (

                      <ul>

                        {locations.map(location => (

                          <li key={location.id}>

                            <strong>
                              {statusLabels[location.status]
                                ?? location.status}
                            </strong>

                            {' — '}

                            {location.wardName
                              ?? 'Poza oddziałem'}

                            <p>
                              <strong>Data:</strong>{' '}
                              {formatDate(location.changedAt)}
                            </p>

                            <p>
                              <strong>Zmienił:</strong>{' '}
                              {location.changedByName
                                ?? `Użytkownik #${location.changedBy}`}
                            </p>

                          </li>

                        ))}

                      </ul>

                    )
                  }

                </section>

              )}

            </article>

          ))}

        </>

      )}

    </section>
  )
}