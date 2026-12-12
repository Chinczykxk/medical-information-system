
import { useEffect, useState } from 'react'
import './App.css'

export default function App() {
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [user, setUser] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  const [showPassword, setShowPassword] = useState(false)
  const [touched, setTouched] = useState({
    username: false,
    password: false
})
  const canSubmit = username.trim().length > 0 && password.length > 0
  const [checkingSession, setCheckingSession] = useState(true)

    useEffect(() => {
      async function restoreSession() {
        try {
          const response = await fetch('/api/auth/me', {
            credentials: 'same-origin'
          })

          const contentType = response.headers.get('content-type')

          if (response.ok && contentType?.includes('application/json')) {
            const currentUser = await response.json()
            setUser(currentUser)
          }
        } catch (error) {
          console.error('Nie udało się sprawdzić sesji:', error)
        } finally {
          setCheckingSession(false)
        }
      }

      restoreSession()
    }, [])
  async function getCurrentUser() {
    const response = await fetch('/api/auth/me')

    if (!response.ok ||
        !response.headers.get('content-type')?.includes('application/json')) {
      return null
    }

    return response.json()
  }

  async function handleLogin(event) {
    event.preventDefault()
    setError('')
    setLoading(true)

    try {
      // Wysyalamy do Spring Security o przygotowanie tokenu CSRF.
      await fetch('/api/auth/csrf')

      // Pobieramy token z ciasteczka XSRF-TOKEN.
      const cookie = document.cookie
        .split('; ')
        .find(row => row.startsWith('XSRF-TOKEN='))

      if (!cookie) {
        throw new Error('Nie udało się pobrać tokenu CSRF.')
      }

      const csrfToken = decodeURIComponent(cookie.split('=')[1])

      // Spring Security oczekuje pól username i password.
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
        body
      })

      // Sprawdzamy, czy Spring Security faktycznie zalogował.
      const currentUser = await getCurrentUser()

      if (!currentUser) {
        setError('Nieprawidłowy login lub hasło.')
        return
      }

      setUser(currentUser)
      setPassword('')
    } catch (err) {
      setError(err.message || 'Nie można połączyć się z serwerem.')
    } finally {
      setLoading(false)
    }
  }

async function handleLogout() {
  setError('')
  setLoading(true)

  try {
    // Pobieramy aktualny token CSRF.
    const csrfResponse = await fetch('/api/auth/csrf')

    if (!csrfResponse.ok) {
      throw new Error('Nie udało się pobrać tokenu CSRF.')
    }

    const cookie = document.cookie
      .split('; ')
      .find(row => row.startsWith('XSRF-TOKEN='))

    if (!cookie) {
      throw new Error('Brak tokenu CSRF.')
    }

    const csrfToken = decodeURIComponent(cookie.split('=')[1])

    // Wylogowanie po stronie Spring Security.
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

    // Potwierdzamy, że sesja już nie jest aktywna.
    const currentUser = await getCurrentUser()

    if (currentUser) {
      throw new Error('Sesja nadal jest aktywna.')
    }

    setUser(null)
    setUsername('')
    setPassword('')
    setShowPassword(false)

  } catch (err) {
    setError(err.message || 'Błąd podczas wylogowania.')
  } finally {
    setLoading(false)
  }
}

    if (checkingSession) {
      return (
          <main className="page">
              <p>Sprawdzanie sesji...</p>
      </main>
     )
  }

    if (user) {
      return (
        <main className="page">
          <section className="login-card">
            <h1 className="login-title">MediFlow</h1>
            <h2>Witaj w systemie!</h2>

            <p>
              Zalogowano jako: <strong>{user.username}</strong>
            </p>

            <p>Panel użytkownika przygotujemy w kolejnym kroku.</p>

            {error && <p className="error">{error}</p>}

            <button
              type="button"
              className="logout-button"
              onClick={handleLogout}
              disabled={loading}
            >
              {loading ? 'Wylogowywanie...' : 'Wyloguj'}
            </button>
          </section>
        </main>
      )
    }


  return (
    <main className="page">
      <section className="login-card">
        <h1 className="login-title">MediFlow</h1>

        <h2>Zaloguj się</h2>
        <p className="subtitle">System informacji medycznej</p>

        <form onSubmit={handleLogin}>
          <label htmlFor="username">Login</label>
          <input
            id="username"
            type="text"
            autoComplete="username"
            placeholder="Wprowadź login"
            value={username}
            onChange={event => setUsername(event.target.value)}
            onBlur={() => setTouched(prev => ({ ...prev, username: true }))}
          />

          {touched.username && !username.trim() && (
            <p className="field-error">Wprowadź login.</p>
          )}

          <label htmlFor="password">Hasło</label>

        <div className="password-wrapper">
          <input
            id="password"
            type={showPassword ? 'text' : 'password'}
            autoComplete="current-password"
            placeholder="Wprowadź hasło"
            value={password}
            onChange={event => setPassword(event.target.value)}
            onBlur={() =>
              setTouched(prev => ({ ...prev, password: true }))
            }
          />

          <button
            type="button"
            className="show-password"
            onClick={() => setShowPassword(prev => !prev)}
            aria-label={showPassword ? 'Ukryj hasło' : 'Pokaż hasło'}
            title={showPassword ? 'Ukryj hasło' : 'Pokaż hasło'}
          >
            {showPassword ? (
              <svg viewBox="0 0 24 24" fill="none"
                   stroke="currentColor" strokeWidth="2"
                   strokeLinecap="round" strokeLinejoin="round">
                <path d="M3 3l18 18" />
                <path d="M10.6 5.1A10.7 10.7 0 0 1 12 5c5.5 0 9 7 9 7a15 15 0 0 1-3.1 3.8" />
                <path d="M6.2 6.2C3.9 7.8 3 12 3 12s3.5 7 9 7c1.7 0 3.2-.7 4.5-1.6" />
              </svg>
            ) : (
              <svg viewBox="0 0 24 24" fill="none"
                   stroke="currentColor" strokeWidth="2"
                   strokeLinecap="round" strokeLinejoin="round">
                <path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12z" />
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

          {error && <p className="error">{error}</p>}

          <button type="submit" disabled={!canSubmit || loading}>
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
