import { useEffect, useState } from 'react'
import DashboardLayout from './components/DashboardLayout'
import TaskList from './components/TaskList'
import TaskForm from './components/TaskForm'
import PatientList from './components/PatientList'
import PatientDashboard from './components/PatientDashboard'
import { getCsrfToken } from './api/request'
import AdminDocumentAudit from './components/AdminDocumentAudit'
import './App.css'

// Sekcje panelu pracownika
const availableSections = [
  'dashboard',
  'tasks',
  'patients',
  'calendar',
  'document-audit'
]

// Pobranie sekcji z adresu
function getSectionFromHash() {
  const section = window.location.hash.replace('#', '')

  return availableSections.includes(section)
    ? section
    : 'dashboard'
}

export default function App() {

  // Formularz logowania
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)

  const [touched, setTouched] = useState({
    username: false,
    password: false
  })

  const canSubmit =
    username.trim().length > 0 &&
    password.length > 0

  // Sesja użytkownika
  const [user, setUser] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [checkingSession, setCheckingSession] = useState(true)

  // Rozpoznanie rodzaju konta
  const [accountType, setAccountType] = useState(null)
  const [patientProfile, setPatientProfile] = useState(null)
  const [accountError, setAccountError] = useState('')

  // Aktywny szpital
  const [activeHospitalId, setActiveHospitalId] = useState(null)

  const hospitals = user?.hospitals ?? []

  const activeHospital = hospitals.find(
    hospital => hospital.hospitalId === activeHospitalId
  ) ?? hospitals[0] ?? null

  // Nawigacja pracownika
  const [activeSection, setActiveSection] = useState(
    getSectionFromHash
  )

  // Moduł zadań
  const [taskRefresh, setTaskRefresh] = useState(0)
  const [showTaskForm, setShowTaskForm] = useState(false)

  const canCreateTasks = [
    'DOCTOR',
    'HEAD_DOCTOR',
    'NURSE'
  ].includes(activeHospital?.role)

  const canViewPatients = [
    'DOCTOR',
    'HEAD_DOCTOR',
    'NURSE',
    'ADMIN'
  ].includes(activeHospital?.role)

  const canViewCalendar = [
    'DOCTOR',
    'HEAD_DOCTOR'
  ].includes(activeHospital?.role)
  // Dostęp do historii dokumentów
  const canViewDocumentAudit =
  activeHospital?.role === 'ADMIN'
  // Pobranie zalogowanego użytkownika
  async function getCurrentUser() {
    const response = await fetch('/api/auth/me', {
      credentials: 'same-origin'
    })

    const contentType = response.headers.get('content-type')

    if (
      !response.ok ||
      !contentType?.includes('application/json')
    ) {
      return null
    }

    return response.json()
  }

  // Przywrócenie sesji
  useEffect(() => {

    let active = true

    async function restoreSession() {
      try {
        const currentUser = await getCurrentUser()

        if (active && currentUser) {
          setUser(currentUser)
        }

      } catch (err) {
        console.error(
          'Nie udało się sprawdzić sesji:',
          err
        )
      } finally {
        if (active) {
          setCheckingSession(false)
        }
      }
    }

    restoreSession()

    return () => {
      active = false
    }

  }, [])

  // Rozpoznanie pracownika lub pacjenta
  useEffect(() => {

    if (!user) {
      setAccountType(null)
      setPatientProfile(null)
      setAccountError('')
      return
    }

    // Konto z przypisaniami do szpitali
    if (user.hospitals?.length > 0) {
      setAccountType('STAFF')
      setPatientProfile(null)
      setAccountError('')
      return
    }

    // Konto bez przypisań sprawdzamy w kartotece pacjentów
    const controller = new AbortController()

    setAccountType(null)
    setPatientProfile(null)
    setAccountError('')

    async function checkPatientAccount() {
      try {
        const response = await fetch('/api/patient/me', {
          credentials: 'same-origin',
          signal: controller.signal
        })

        if (response.status === 403 || response.status === 404) {
          if (!controller.signal.aborted) {
            setAccountType('UNASSIGNED')
          }
          return
        }

        if (!response.ok) {
          throw new Error(
            `Nie udało się sprawdzić konta (${response.status}).`
          )
        }

        const profile = await response.json()

        if (!profile || profile.id == null) {
          throw new Error('Nieprawidłowy profil pacjenta.')
        }

        if (!controller.signal.aborted) {
          setPatientProfile(profile)
          setAccountType('PATIENT')
        }

      } catch (err) {

        if (
          err.name !== 'AbortError' &&
          !controller.signal.aborted
        ) {
          setAccountError(err.message)
          setAccountType('ERROR')
        }

      }
    }

    checkPatientAccount()

    return () => controller.abort()

  }, [user])

  // Nawigacja pracownika
  useEffect(() => {

    function handleHashChange() {
      setActiveSection(getSectionFromHash())
    }

    window.addEventListener('hashchange', handleHashChange)

    return () => {
      window.removeEventListener(
        'hashchange',
        handleHashChange
      )
    }

  }, [])

  // Logowanie
  async function handleLogin(event) {
    event.preventDefault()

    setError('')
    setLoading(true)

    try {
      const csrfToken = await getCsrfToken()

      const body = new URLSearchParams({
        username,
        password
      })

      await fetch('/login', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/x-www-form-urlencoded',
          'X-XSRF-TOKEN': csrfToken
        },
        credentials: 'same-origin',
        body
      })

      const currentUser = await getCurrentUser()

      if (!currentUser) {
        setError('Nieprawidłowy login lub hasło.')
        return
      }

      setUser(currentUser)
      setAccountType(null)
      setPatientProfile(null)
      setActiveHospitalId(null)
      setTaskRefresh(0)
      setShowTaskForm(false)
      setActiveSection('dashboard')
      window.location.hash = 'dashboard'
      setPassword('')

    } catch (err) {
      setError(
        err.message || 'Nie można połączyć się z serwerem.'
      )
    } finally {
      setLoading(false)
    }
  }

  // Wylogowanie
  async function handleLogout() {
    setError('')
    setLoading(true)

    try {
      const csrfToken = await getCsrfToken()

      const response = await fetch('/logout', {
        method: 'POST',
        headers: {
          'X-XSRF-TOKEN': csrfToken
        },
        credentials: 'same-origin'
      })

      if (!response.ok) {
        throw new Error('Nie udało się wylogować.')
      }

      const currentUser = await getCurrentUser()

      if (currentUser) {
        throw new Error('Sesja nadal jest aktywna.')
      }

      setUser(null)
      setAccountType(null)
      setPatientProfile(null)
      setActiveHospitalId(null)
      setTaskRefresh(0)
      setShowTaskForm(false)
      setActiveSection('dashboard')

      window.location.hash = 'dashboard'

      setUsername('')
      setPassword('')
      setShowPassword(false)

    } catch (err) {
      setError(
        err.message || 'Błąd podczas wylogowania.'
      )
    } finally {
      setLoading(false)
    }
  }

  // Zmiana szpitala
  function handleHospitalChange(hospitalId) {
    setActiveHospitalId(hospitalId)
    setShowTaskForm(false)
    setError('')
  }

  // Zmiana sekcji pracownika
  function handleSectionChange(section) {

    if (!availableSections.includes(section)) {
      return
    }

    if (section === 'patients' && !canViewPatients) {
      return
    }

    if (section === 'calendar' && !canViewCalendar) {
      return
    }
    if (section === 'document-audit' && !canViewDocumentAudit) {
  return
}

    setActiveSection(section)
    setShowTaskForm(false)
    setError('')

    window.location.hash = section
  }

  // Kontrola dostępności sekcji
  const sectionAllowed =(activeSection !== 'patients' || canViewPatients) &&(activeSection !== 'calendar' || canViewCalendar) &&
    (activeSection !== 'document-audit' || canViewDocumentAudit)

  const currentSection = sectionAllowed
    ? activeSection
    : 'dashboard'

  // Sprawdzanie sesji
  if (checkingSession) {
    return (
      <main className="page">
        <p>Sprawdzanie sesji...</p>
      </main>
    )
  }

  // Formularz logowania
  if (!user) {
    return (
      <main className="page">

        <section className="login-card">

          <h1 className="login-title">
            MediFlow
          </h1>

          <h2>Zaloguj się</h2>

          <p className="subtitle">
            System informacji medycznej
          </p>

          <form onSubmit={handleLogin}>

            <label htmlFor="username">
              Login
            </label>

            <input
              id="username"
              type="text"
              autoComplete="username"
              placeholder="Wprowadź login"
              value={username}
              onChange={event => setUsername(event.target.value)}
              onBlur={() =>
                setTouched(prev => ({
                  ...prev,
                  username: true
                }))
              }
            />

            {touched.username && !username.trim() && (
              <p className="field-error">
                Wprowadź login.
              </p>
            )}

            <label htmlFor="password">
              Hasło
            </label>

            <div className="password-wrapper">

              <input
                id="password"
                type={showPassword ? 'text' : 'password'}
                autoComplete="current-password"
                placeholder="Wprowadź hasło"
                value={password}
                onChange={event =>
                  setPassword(event.target.value)
                }
                onBlur={() =>
                  setTouched(prev => ({
                    ...prev,
                    password: true
                  }))
                }
              />

              <button
                type="button"
                className="show-password"
                onClick={() =>
                  setShowPassword(prev => !prev)
                }
                aria-label={
                  showPassword
                    ? 'Ukryj hasło'
                    : 'Pokaż hasło'
                }
                title={
                  showPassword
                    ? 'Ukryj hasło'
                    : 'Pokaż hasło'
                }
              >

                {showPassword ? (

                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M3 3l18 18" />
                    <path d="M10.6 5.1A10.7 10.7 0 0 1 12 5c5.5 0 9 7 9 7a15 15 0 0 1-3.1 3.8" />
                    <path d="M6.2 6.2C3.9 7.8 3 12 3 12s3.5 7 9 7c1.7 0 3.2-.7 4.5-1.6" />
                  </svg>

                ) : (

                  <svg
                    viewBox="0 0 24 24"
                    fill="none"
                    stroke="currentColor"
                    strokeWidth="2"
                    strokeLinecap="round"
                    strokeLinejoin="round"
                  >
                    <path d="M2 12s3.5-7 10-7 10 7 10 7S2 12 2 12z" />
                    <circle cx="12" cy="12" r="3" />
                  </svg>

                )}

              </button>

            </div>

            {password.length > 0 && password.length < 12 && (
              <p className="password-hint">
                Hasło ma mniej niż 12 znaków.
              </p>
            )}

            {touched.password && !password && (
              <p className="field-error">
                Wprowadź hasło.
              </p>
            )}

            {error && (
              <p className="error">
                {error}
              </p>
            )}

            <button
              type="submit"
              disabled={!canSubmit || loading}
            >
              {loading ? 'Logowanie...' : 'Zaloguj się'}
            </button>

          </form>

          <p className="footer">
            Dostęp wyłącznie dla uprawnionych użytkowników
          </p>

        </section>

      </main>
    )
  }

  // Sprawdzanie rodzaju konta
  if (accountType === null) {
    return (
      <main className="page">
        <p>Rozpoznawanie konta użytkownika...</p>
      </main>
    )
  }

  // Błąd rozpoznania konta
  if (accountType === 'ERROR') {
    return (
      <main className="page">

        <section className="login-card">

          <h2>Nie udało się otworzyć panelu</h2>

          <p className="error" role="alert">
            {accountError}
          </p>

          <button
            type="button"
            className="logout-button"
            onClick={handleLogout}
            disabled={loading}
          >
            Wyloguj
          </button>

        </section>

      </main>
    )
  }

  // Konto bez przypisanej roli
  if (accountType === 'UNASSIGNED') {
    return (
      <main className="page">

        <section className="login-card">

          <h2>Brak przypisanego panelu</h2>

          <p>
            Konto nie jest powiązane z kartoteką pacjenta
            ani z aktywnym przypisaniem personelu.
          </p>

          <button
            type="button"
            className="logout-button"
            onClick={handleLogout}
            disabled={loading}
          >
            Wyloguj
          </button>

        </section>

      </main>
    )
  }

  // Panel pacjenta
  if (accountType === 'PATIENT' && patientProfile) {
    return (
      <PatientDashboard
        key={user.id}
        user={user}
        patient={patientProfile}
        onLogout={handleLogout}
        logoutLoading={loading}
      />
    )
  }

  // Panel pracownika
  if (accountType === 'STAFF') {
    return (
      <DashboardLayout
        user={user}
        activeHospital={activeHospital}
        activeSection={currentSection}
        onSectionChange={handleSectionChange}
        onHospitalChange={handleHospitalChange}
        onLogout={handleLogout}
        loading={loading}
      >

        {['dashboard', 'tasks'].includes(currentSection) && (

          <section className="tasks-section">

            <div className="tasks-heading">

              <h3>Zadania oddziałowe</h3>

              {canCreateTasks && (
                <button
                  type="button"
                  className="task-add-button"
                  onClick={() =>
                    setShowTaskForm(prev => !prev)
                  }
                >
                  {showTaskForm
                    ? 'Anuluj'
                    : 'Dodaj zadanie'}
                </button>
              )}

            </div>

            {showTaskForm && canCreateTasks && (

              <TaskForm
                key={activeHospital?.hospitalId}
                hospitalId={activeHospital.hospitalId}
                onSaved={() => {
                  setTaskRefresh(prev => prev + 1)
                  setShowTaskForm(false)
                }}
              />

            )}

            {!showTaskForm && (

              <TaskList
                key={`${activeHospital?.hospitalId ?? 'none'}-${taskRefresh}`}
                hospitalId={activeHospital?.hospitalId}
                role={activeHospital?.role}
                userId={user.id}
              />

            )}

          </section>

        )}

        {currentSection === 'patients' && canViewPatients && (
          <PatientList
            key={activeHospital?.hospitalId ?? 'none'}
            hospitalId={activeHospital?.hospitalId}
          />
                )}

                {/* LISTA PACJENTÓW */}
                {currentSection === 'patients' && canViewPatients && (
                  <PatientList
                    key={activeHospital?.hospitalId ?? 'none'}
                    hospitalId={activeHospital?.hospitalId}
                  />
                )}

                {/* HISTORIA DOKUMENTÓW DLA ADMINISTRATORA */}
                {currentSection === 'document-audit' &&
                  canViewDocumentAudit && (

                    <AdminDocumentAudit
                      key={activeHospital?.hospitalId ?? 'none'}
                      hospitalId={activeHospital?.hospitalId}
                    />

                  )}

                {/* KALENDARZ */}
                {currentSection === 'calendar' && canViewCalendar && (

          <section className="tasks-section">

            <h3>Kalendarz</h3>

            <p>
              Moduł kalendarza nie został jeszcze
              zaimplementowany.
            </p>

          </section>

        )}

        {error && (
          <p className="error" role="alert">
            {error}
          </p>
        )}

      </DashboardLayout>
    )
  }

  return null
}