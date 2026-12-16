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

// Nazwy rodzajów dokumentów
const documentTypeLabels = {
  LAB_RESULT: 'Wyniki badań',
  DISCHARGE_SUMMARY: 'Karta wypisowa',
  MEDICAL_REPORT: 'Raport medyczny',
  OTHER: 'Inny dokument'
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

// Formatowanie rozmiaru dokumentu
function formatFileSize(bytes) {
  if (bytes < 1024) {
    return `${bytes} B`
  }

  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }

  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

// Panel zalogowanego pacjenta
export default function PatientDashboard({
  user,
  patient,
  onLogout,
  logoutLoading
}) {

  const [activeSection, setActiveSection] = useState('profile')

  // Hospitalizacje
  const [stays, setStays] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  // Dokumenty
  const [documents, setDocuments] = useState([])
  const [documentsLoading, setDocumentsLoading] = useState(false)
  const [documentsError, setDocumentsError] = useState('')
  const [downloadingId, setDownloadingId] = useState(null)

  // Pobranie własnych hospitalizacji
  useEffect(() => {
    const controller = new AbortController()

    setLoading(true)
    setError('')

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

  // Pobranie dokumentów po otwarciu zakładki
  useEffect(() => {
    if (activeSection !== 'documents') {
      return
    }

    const controller = new AbortController()

    setDocumentsLoading(true)
    setDocumentsError('')

    apiRequest('/api/patient/me/documents', {
      signal: controller.signal
    })
      .then(data => {
        if (!Array.isArray(data)) {
          throw new Error('Nieprawidłowa lista dokumentów.')
        }

        if (!controller.signal.aborted) {
          setDocuments(data)
        }
      })
      .catch(err => {
        if (
          err.name !== 'AbortError' &&
          !controller.signal.aborted
        ) {
          setDocumentsError(err.message)
        }
      })
      .finally(() => {
        if (!controller.signal.aborted) {
          setDocumentsLoading(false)
        }
      })

    return () => controller.abort()
  }, [activeSection])

  // Wybór zakładki
  function selectSection(section) {
    setActiveSection(section)
  }

  // Pobieranie dokumentu medycznego
  async function downloadDocument(fileDocument) {

    setDownloadingId(fileDocument.id)
    setDocumentsError('')

    try {
      // Pobranie dokumentu z backendu
      const response = await fetch(
        `/api/patient/me/documents/${fileDocument.id}/download`,
        {
          method: 'GET',
          credentials: 'same-origin'
        }
      )

      if (!response.ok) {
        throw new Error(
          `Nie udało się pobrać dokumentu. Kod: ${response.status}`
        )
      }

      // Zamiana odpowiedzi na plik
      const blob = await response.blob()

      // Utworzenie tymczasowego adresu pliku
      const url = URL.createObjectURL(blob)

      // Utworzenie elementu HTML do pobierania
      const link = document.createElement('a')

      link.href = url
      link.download = fileDocument.originalFilename || 'dokument'

      // Rozpoczęcie pobierania
      document.body.appendChild(link)
      link.click()
      link.remove()

      // Zwolnienie tymczasowego adresu
      setTimeout(() => {
        URL.revokeObjectURL(url)
      }, 1000)

    } catch (err) {
      setDocumentsError(err.message)

    } finally {
      setDownloadingId(null)
    }
  }

  // Lista aktualnych hospitalizacji
  // POPRAWKA: wcześniej brakowało tej zmiennej
  const activeStays = stays.filter(
    stay => stay.dischargedAt === null
  )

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

          <a
            href="#my-documents"
            aria-current={
              activeSection === 'documents'
                ? 'page'
                : undefined
            }
            onClick={event => {
              event.preventDefault()
              selectSection('documents')
            }}
          >
            Moje dokumenty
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

        {/* MÓJ PROFIL */}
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
                {activeStays.length === 0 ? (

                  <p>
                    Nie masz aktualnie aktywnej hospitalizacji.
                  </p>

                ) : (

                  activeStays.map(stay => (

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

                    </article>

                  ))

                )}
              </>
            )}

          </section>

        )}

        {/* MOJE POBYTY */}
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

        {/* MOJE DOKUMENTY */}
        {activeSection === 'documents' && (

          <section className="tasks-section">

            <div className="tasks-heading">
              <h3>Moje dokumenty medyczne</h3>
            </div>

            <p>
              Dokumenty udostępnione Ci przez personel medyczny.
            </p>

            {documentsLoading && (
              <p>Ładowanie dokumentów...</p>
            )}

            {documentsError && (
              <p className="error" role="alert">
                {documentsError}
              </p>
            )}

            {!documentsLoading &&
              !documentsError &&
              documents.length === 0 && (

                <p>
                  Nie masz jeszcze udostępnionych dokumentów.
                </p>

              )}

            {!documentsLoading && documents.map(doc => (

              <article
                className="task-card"
                key={doc.id}
              >

                <h4>{doc.title}</h4>

                <p>
                  <strong>Rodzaj:</strong>{' '}
                  {documentTypeLabels[doc.documentType]
                    ?? doc.documentType}
                </p>

                <p>
                  <strong>Nazwa pliku:</strong>{' '}
                  {doc.originalFilename}
                </p>

                <p>
                  <strong>Rozmiar:</strong>{' '}
                  {formatFileSize(doc.fileSizeBytes)}
                </p>

                <p>
                  <strong>Dodano:</strong>{' '}
                  {formatDate(doc.uploadedAt)}
                </p>

                <button
                  type="button"
                  disabled={downloadingId !== null}
                  onClick={() => downloadDocument(doc)}
                >
                  {downloadingId === doc.id
                    ? 'Pobieranie...'
                    : 'Pobierz dokument'}
                </button>

              </article>

            ))}

          </section>

        )}

      </main>

    </div>
  )
}