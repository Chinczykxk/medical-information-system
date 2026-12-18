
import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'

// Formatowanie daty utworzenia zalecenia
function formatRecommendationDate(value) {
  if (!value) {
    return 'Brak daty'
  }

  const date = new Date(value)

  return Number.isNaN(date.getTime())
    ? 'Nieprawidłowa data'
    : date.toLocaleString('pl-PL')
}

// Zalecenia lekarza przypisane do jednej hospitalizacji
export default function RecommendationPanel({
  hospitalId,
  patientId,
  hospitalStayId
}) {

  const [recommendations, setRecommendations] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const [title, setTitle] = useState('')
  const [content, setContent] = useState('')

  const [saving, setSaving] = useState(false)
  const [saveError, setSaveError] = useState('')
  const [saveSuccess, setSaveSuccess] = useState('')

  const [showForm, setShowForm] = useState(false)

  // Pobranie zaleceń wybranej hospitalizacji
  useEffect(() => {

    const controller = new AbortController()

    setLoading(true)
    setError('')
    setRecommendations([])

    apiRequest(
      `/api/hospitals/${hospitalId}/patients/${patientId}/recommendations?hospitalStayId=${hospitalStayId}`,
      { signal: controller.signal }
    )
      .then(data => {

        if (!Array.isArray(data)) {
          throw new Error('Nieprawidłowa lista zaleceń.')
        }

        if (!controller.signal.aborted) {
          setRecommendations(data)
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

  }, [hospitalId, patientId, hospitalStayId])

  // Dodanie zalecenia i odświeżenie listy
  async function addRecommendation(event) {

    event.preventDefault()

    setSaveError('')
    setSaveSuccess('')

    const cleanTitle = title.trim()
    const cleanContent = content.trim()

    if (!cleanTitle || !cleanContent) {
      setSaveError('Uzupełnij tytuł i treść zalecenia.')
      return
    }

    setSaving(true)

    try {

      const url =
        `/api/hospitals/${hospitalId}/patients/${patientId}/recommendations`

      const result = await apiRequest(url, {
        method: 'POST',
        body: {
          hospitalStayId,
          title: cleanTitle,
          content: cleanContent
        }
      })

      // Pobieramy aktualne zalecenia po zapisie
      const updatedRecommendations = await apiRequest(
        `${url}?hospitalStayId=${hospitalStayId}`
      )

      if (!Array.isArray(updatedRecommendations)) {
        throw new Error('Nie udało się odświeżyć listy zaleceń.')
      }

      setRecommendations(updatedRecommendations)

      setTitle('')
      setContent('')
      setShowForm(false)

      setSaveSuccess(
        `Zalecenie #${result.recommendationId} zostało dodane.`
      )

    } catch (err) {

      setSaveError(
        err.message || 'Nie udało się zapisać zalecenia.'
      )

    } finally {

      setSaving(false)
    }
  }

  return (
    <section className="task-history">

      <h4>Zalecenia lekarskie</h4>

      <p>
        Zalecenia przypisane do hospitalizacji
        #{hospitalStayId}.
      </p>

      <div className="task-actions">

        <button
          type="button"
          disabled={saving}
          onClick={() => {
            setShowForm(current => !current)
            setSaveError('')
            setSaveSuccess('')
          }}
        >
          {showForm
            ? 'Zamknij formularz'
            : 'Dodaj zalecenie'}
        </button>

      </div>

      {saveSuccess && (
        <p className="task-success" role="status">
          {saveSuccess}
        </p>
      )}

      {showForm && (

        <form
          className="task-form"
          onSubmit={addRecommendation}
        >

          <h4>Nowe zalecenie</h4>

          <label htmlFor={`recommendation-title-${hospitalStayId}`}>
            Tytuł
          </label>

          <input
            id={`recommendation-title-${hospitalStayId}`}
            type="text"
            maxLength={200}
            value={title}
            disabled={saving}
            onChange={event => setTitle(event.target.value)}
            placeholder="Np. Kontrola ciśnienia"
            required
          />

          <label htmlFor={`recommendation-content-${hospitalStayId}`}>
            Treść zalecenia
          </label>

          <textarea
            id={`recommendation-content-${hospitalStayId}`}
            rows={5}
            maxLength={5000}
            value={content}
            disabled={saving}
            onChange={event => setContent(event.target.value)}
            placeholder="Wpisz zalecenie dla pacjenta..."
            required
          />

          <p>{content.length}/5000 znaków</p>

          {saveError && (
            <p className="error" role="alert">
              {saveError}
            </p>
          )}

          <button
            type="submit"
            disabled={saving || !title.trim() || !content.trim()}
          >
            {saving ? 'Zapisywanie...' : 'Zapisz zalecenie'}
          </button>

        </form>

      )}

      {loading && (
        <p>Ładowanie zaleceń...</p>
      )}

      {error && (
        <p className="error" role="alert">
          {error}
        </p>
      )}

      {!loading && !error && recommendations.length === 0 && (
        <p>Brak aktywnych zaleceń dla tej hospitalizacji.</p>
      )}

      {!loading && !error && recommendations.map(item => (

        <article className="task-card" key={item.id}>

          <h4>{item.title}</h4>

          <p>{item.content}</p>

          <p>
            <strong>Autor:</strong>{' '}
            {item.authorName}
          </p>

          <p>
            <strong>Dodano:</strong>{' '}
            {formatRecommendationDate(item.createdAt)}
          </p>

          <p>
            <strong>Status:</strong> Aktywne
          </p>

        </article>

      ))}

    </section>
  )
}
