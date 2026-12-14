import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'
import './DashboardLayout.css'
import './TaskPanel.css'

// Nazwy statusów hospitalizacji
const statusLabels = {
  ON_WARD: 'Na oddziale',
  IN_TRANSPORT: 'W transporcie',
  ON_EXAMINATION: 'Na badaniu',
  DISCHARGED: 'Wypisany'
}

// Formatowanie daty
function formatDate(value, withTime = true) {
  if (!value) {
    return 'Brak'
  }

  const date = withTime
    ? new Date(value)
    : new Date(`${value}T12:00:00`)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return withTime
    ? date.toLocaleString('pl-PL')
    : date.toLocaleDateString('pl-PL')
}

// Panel zalogowanego pacjenta
export default function PatientDashboard({
  user,
  patient,
  onLogout,
  logoutLoading
}) {

  const [activeSection, setActiveSection] = useState('profile')
  const [stays, setStays] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  // Pobranie własnych hospitalizacji
  useEffect(() => {
    const controller = new AbortController()

    setLoading(true)
    setError('')
    setStays([])

    apiRequest('/api/patient/me/stays', {
      signal: controller.signal
    })
      .then(data => {
        if (!Array.isArray(data)) {
          throw new Error('Nieprawidłowa historia hospitalizacji.')
        }

        if (!controller.signal.aborted) {
          setStays(data)
        }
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
          setLoading(false)
        }
      })

    return () => controller.abort()
  }, [])

  // Wybór zakładki pacjenta
  function selectSection(section) {
    setActiveSection(section)
  }

  return (
    <div className="dashboard">

      <aside className="sidebar">

        <h1 className="sidebar-brand">
          MediFlow
        </h1>

        <nav
          className="sidebar-nav"
          aria-label="Menu pacjenta"
        >

          <a
            href="#profile"
            aria-current={
              activeSection === 'profile'
                ? 'page'
                : undefined
            }
            onClick={event => {
              event.preventDefault()
              selectSection('profile')
            }}
          >
            Mój profil
          </a>

          <a
            href="#my-stays"
            aria-current={
              activeSection === 'stays'
                ? 'page'
                : undefined
            }
            onClick={event => {
              event.preventDefault()
              selectSection('stays')
            }}
          >
            Moje pobyty
          </a>

        </nav>

        <div className="sidebar-bottom">

          <span>
            {user.username}
          </span>

          <button
            type="button"
            className="sidebar-logout"
            onClick={onLogout}
            disabled={logoutLoading}
          >
            {logoutLoading
              ? 'Wylogowywanie...'
              : 'Wyloguj'}
          </button>

        </div>

      </aside>

      <main className="dashboard-content">

        <header className="dashboard-header">

          <h2>Panel pacjenta</h2>

          <p>
            Witaj, {patient.firstName} {patient.lastName}
          </p>

        </header>

        {activeSection === 'profile' && (

          <section className="tasks-section">

            <div className="tasks-heading">
              <h3>Mój profil</h3>
            </div>

            <article className="task-card">

              <h4>
                {patient.firstName} {patient.lastName}
              </h4>

              <p>
                <strong>Imię:</strong>{' '}
                {patient.firstName}
              </p>

              <p>
                <strong>Nazwisko:</strong>{' '}
                {patient.lastName}
              </p>

              <p>
                <strong>Data urodzenia:</strong>{' '}
                {formatDate(patient.dateOfBirth, false)}
              </p>

              <p>
                <strong>Login:</strong>{' '}
                {user.username}
              </p>

            </article>

            <div
              className="tasks-heading"
              style={{ marginTop: '30px' }}
            >
              <h3>Moje aktualne pobyty</h3>
            </div>

            {loading && (
              <p>Ładowanie hospitalizacji...</p>
            )}

            {error && (
              <p className="error" role="alert">
                {error}
              </p>
            )}

            {!loading && !error && (
              <>
                {stays.filter(
                  stay => stay.dischargedAt === null
                ).length === 0 ? (

                  <p>
                    Nie masz aktualnie aktywnej hospitalizacji.
                  </p>

                ) : (

                  stays
                    .filter(stay => stay.dischargedAt === null)
                    .map(stay => (

                      <article
                        className="task-card"
                        key={stay.id}
                      >

                        <h4>{stay.hospitalName}</h4>

                        <p>
                          <strong>Oddział prowadzący:</strong>{' '}
                          {stay.homeWardName}
                        </p>

                        <p>
                          <strong>Aktualna lokalizacja:</strong>{' '}
                          {stay.currentWardName
                            ?? 'Poza oddziałem'}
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

                      </article>

                    ))

                )}
              </>
            )}

          </section>

        )}

        {activeSection === 'stays' && (

          <section className="tasks-section">

            <div className="tasks-heading">
              <h3>Moje pobyty w szpitalach</h3>
            </div>

            <p>
              Historia Twoich hospitalizacji.
            </p>

            {loading && (
              <p>Ładowanie historii pobytów...</p>
            )}

            {error && (
              <p className="error" role="alert">
                {error}
              </p>
            )}

            {!loading && !error && stays.length === 0 && (
              <p>
                Nie masz jeszcze zarejestrowanych pobytów.
              </p>
            )}

            {!loading && !error && stays.map(stay => (

              <article
                className="task-card"
                key={stay.id}
              >

                <h4>{stay.hospitalName}</h4>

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

              </article>

            ))}

          </section>

        )}

      </main>

    </div>
  )
}