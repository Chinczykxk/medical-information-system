// Jedno miejsce do obsługi CSRF i odpowiedzi serwera.
export async function getCsrfToken() {
  const response = await fetch('/api/auth/csrf', { credentials: 'same-origin' })

  if (!response.ok) {
    throw new Error('Nie udało się pobrać tokenu CSRF.')
  }

  const cookie = document.cookie
    .split('; ')
    .find(part => part.startsWith('XSRF-TOKEN='))

  if (!cookie) {
    throw new Error('Brak tokenu CSRF.')
  }

  return decodeURIComponent(cookie.substring('XSRF-TOKEN='.length))
}

export async function apiRequest(url, options = {}) {
  const method = options.method ?? 'GET'
  const headers = { ...options.headers }

  if (!['GET', 'HEAD', 'OPTIONS'].includes(method.toUpperCase())) {
    headers['X-XSRF-TOKEN'] = await getCsrfToken()
  }

  if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
  }

  const response = await fetch(url, {
    method,
    credentials: 'same-origin',
    headers,
    signal: options.signal,
    body: options.body === undefined
      ? undefined
      : JSON.stringify(options.body)
  })

  if (!response.ok) {
    const message = {
      401: 'Zaloguj się ponownie.',
      403: 'Brak uprawnień do tej operacji lub nieprawidłowa sesja.',
      409: 'Zadanie zostało już zmienione. Odśwież listę.'
    }[response.status] ?? `Błąd serwera (${response.status}).`

    throw new Error(message)
  }

  if (response.status === 204) {
    return null
  }

  const type = response.headers.get('content-type') ?? ''

  return type.includes('application/json')
    ? response.json()
    : null
}