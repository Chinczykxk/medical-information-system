import { useEffect, useState } from 'react'
import DashboardLayout from './components/DashboardLayout'
import TaskList from './components/TaskList'
import TaskForm from './components/TaskForm'
import { getCsrfToken } from './api/request'
import './App.css'

export default function App() {

  // Dane formularza logowania
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [showPassword, setShowPassword] = useState(false)

  // Walidacja formularza
  const [touched, setTouched] = useState({
    username: false,
    password: false
  })

  const canSubmit =
    username.trim().length > 0 &&
    password.length > 0

  // Uwierzytelnianie i stan aplikacji
  const [user, setUser] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [checkingSession, setCheckingSession] = useState(true)

  // Wybór aktywnego szpitala
  const [activeHospitalId, setActiveHospitalId] = useState(null)

  const hospitals = user?.hospitals ?? []

  const activeHospital = hospitals.find(
    hospital => hospital.hospitalId === activeHospitalId
  ) ?? hospitals[0] ?? null

  // Obsługa zadań
  const [taskRefresh, setTaskRefresh] = useState(0)
  const [showTaskForm, setShowTaskForm] = useState(false)

  // Sprawdzanie sesji po uruchomieniu aplikacji
  useEffect(() => {
    async function restoreSession() {
      try {
        const response = await fetch('/api/auth/me', {
          credentials: 'same-origin'
        })

        const contentType = response.headers.get('content-type')

        if (
          response.ok &&
          contentType?.includes('application/json')
        ) {
          const currentUser = await response.json()
          setUser(currentUser)
        }

      } catch (err) {
        console.error(
          'Nie udało się sprawdzić sesji:',
          err
        )
      } finally {
        setCheckingSession(false)
      }
    }

    restoreSession()
  }, [])

  // Pobieranie aktualnie zalogowanego użytkownika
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

  // Logowanie użytkownika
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
      setActiveHospitalId(null)
      setTaskRefresh(0)
      setShowTaskForm(false)
      setPassword('')

    } catch (err) {
      setError(
        err.message || 'Nie można połączyć się z serwerem.'
      )
    } finally {
      setLoading(false)
    }
  }

  // Wylogowanie użytkownika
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
      setActiveHospitalId(null)
      setTaskRefresh(0)
      setShowTaskForm(false)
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

  // Zmiana aktywnego szpitala
  function handleHospitalChange(hospitalId) {
    setActiveHospitalId(hospitalId)
    setShowTaskForm(false)
  }

  // Ekran sprawdzania sesji
  if (checkingSession) {
    return (
      <main className="page">
        <p>Sprawdzanie sesji...</p>
      </main>
    )
  }

  // Panel zalogowanego użytkownika
  if (user) {
    return (
      <DashboardLayout
        user={user}
        activeHospital={activeHospital}
        onHospitalChange={handleHospitalChange}
        onLogout={handleLogout}
        loading={loading}
      >
        <section className="tasks-section">

          <div className="tasks-heading">
            <h3>Zadania oddziałowe</h3>

            {[
              'DOCTOR',
              'HEAD_DOCTOR',
              'NURSE'
            ].includes(activeHospital?.role) && (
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

          {showTaskForm && [
            'DOCTOR',
            'HEAD_DOCTOR',
            'NURSE'
          ].includes(activeHospital?.role) && (
            <TaskForm
              key={activeHospital.hospitalId}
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

        {error && (
          <p className="error">{error}</p>
        )}

      </DashboardLayout>
    )
  }

  // Formularz logowania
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
                  <path d="M2 12s3.5-7 10-7 10 7 10 7s-3.5 7-10 7S2 12 2 12z" />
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
            <p className="error">{error}</p>
          )}

          <button
            type="submit"
            disabled={!canSubmit || loading}
          >
            {loading
              ? 'Logowanie...'
              : 'Zaloguj się'}
          </button>

        </form>

        <p className="footer">
          Dostęp wyłącznie dla uprawnionych użytkowników
        </p>

      </section>

    </main>
  )
}