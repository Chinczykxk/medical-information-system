import { useEffect, useState } from 'react'
import { apiRequest } from '../api/request'
import './TaskPanel.css'

// Nazwy statusów dokumentów
const statusLabels = {
  ACTIVE: 'Aktywny',
  WITHDRAWN: 'Wycofany'
}

// Formatowanie daty i godziny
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

// Historia dokumentów dostępna dla administratora szpitala
export default function AdminDocumentAudit({ hospitalId }) {

  const [documents, setDocuments] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  // Filtr dokumentów
  const [statusFilter, setStatusFilter] = useState('ALL')

  // Rozwinięty dokument
  const [expandedDocumentId, setExpandedDocumentId] = useState(null)

  // Ponowne pobranie danych
  const [refreshKey, setRefreshKey] = useState(0)

  // Pobranie historii dokumentów z backendu
  useEffect(() => {

    if (!hospitalId) {
      setDocuments([])
      setLoading(false)
      return
    }

    const controller = new AbortController()

    setLoading(true)
    setError('')
    setDocuments([])
    setExpandedDocumentId(null)

    apiRequest(
      `/api/hospitals/${hospitalId}/admin/document-audit`,
      {
        signal: controller.signal
      }
    )
      .then(data => {

        if (!Array.isArray(data)) {
          throw new Error(
            'Nieprawidłowa odpowiedź serwera.'
          )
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
          setError(err.message)
        }

      })
      .finally(() => {

        if (!controller.signal.aborted) {
          setLoading(false)
        }

      })

    return () => controller.abort()

  }, [hospitalId, refreshKey])

  // Ręczne odświeżenie historii
  function refreshDocuments() {
    setRefreshKey(current => current + 1)
  }

  // Rozwinięcie szczegółów dokumentu
  function toggleDetails(documentId) {

    setExpandedDocumentId(current =>
      current === documentId ? null : documentId
    )
  }

  // Filtrowanie dokumentów według statusu
  const filteredDocuments = documents.filter(doc => {

    if (statusFilter === 'ALL') {
      return true
    }

    return doc.status === statusFilter
  })

  // Liczba dokumentów aktywnych
  const activeCount = documents.filter(
    doc => doc.status === 'ACTIVE'
  ).length

  // Liczba dokumentów wycofanych
  const withdrawnCount = documents.filter(
    doc => doc.status === 'WITHDRAWN'
  ).length

  return (

    <section className="tasks-section">

      {/* NAGŁÓWEK */}

      <div className="tasks-heading">

        <h3>Audyt dokumentów medycznych</h3>

        <button
          type="button"
          className="task-add-button"
          onClick={refreshDocuments}
          disabled={loading}
        >
          Odśwież
        </button>

      </div>

      <p>
        Historia dokumentów dodanych i wycofanych
        w wybranym szpitalu.
      </p>

      <p>
        Administrator ma dostęp do informacji o operacjach,
        ale nie do zawartości dokumentów medycznych.
      </p>

      {/* PODSUMOWANIE */}

      {!loading && !error && (

        <div className="task-card">

          <h4>Podsumowanie</h4>

          <p>
            <strong>Wszystkie dokumenty:</strong>{' '}
            {documents.length}
          </p>

          <p>
            <strong>Aktywne:</strong>{' '}
            {activeCount}
          </p>

          <p>
            <strong>Wycofane:</strong>{' '}
            {withdrawnCount}
          </p>

        </div>

      )}

      {/* FILTR */}

      <div className="task-form">

        <label htmlFor="document-status-filter">
          Filtruj według statusu
        </label>

        <select
          id="document-status-filter"
          value={statusFilter}
          onChange={event => {
            setStatusFilter(event.target.value)
            setExpandedDocumentId(null)
          }}
        >

          <option value="ALL">
            Wszystkie dokumenty
          </option>

          <option value="ACTIVE">
            Aktywne dokumenty
          </option>

          <option value="WITHDRAWN">
            Wycofane dokumenty
          </option>

        </select>

      </div>

      {/* KOMUNIKATY */}

      {loading && (
        <p>Ładowanie historii dokumentów...</p>
      )}

      {error && (

        <p className="error" role="alert">
          {error}
        </p>

      )}

      {!loading &&
        !error &&
        filteredDocuments.length === 0 && (

          <p>
            Brak dokumentów spełniających wybrane kryteria.
          </p>

        )}

      {/* LISTA DOKUMENTÓW */}

      {!loading &&
        !error &&
        filteredDocuments.map(doc => (

          <article
            className="task-card"
            key={doc.documentId}
          >

            <h4>
              Dokument #{doc.documentId}
            </h4>

            <p>
              <strong>Status:</strong>{' '}
              {statusLabels[doc.status] ?? doc.status}
            </p>

            <p>
              <strong>ID pacjenta:</strong>{' '}
              {doc.patientId}
            </p>

            <p>
              <strong>Hospitalizacja:</strong>{' '}
              {doc.hospitalStayId
                ? `#${doc.hospitalStayId}`
                : 'Niepowiązany z hospitalizacją'}
            </p>

            <p>
              <strong>Dodał:</strong>{' '}
              {doc.uploadedByName
                ?? `Użytkownik #${doc.uploadedBy}`}
            </p>

            <p>
              <strong>Data dodania:</strong>{' '}
              {formatDate(doc.uploadedAt)}
            </p>

            {/* INFORMACJE O WYCOFANIU */}

            {doc.status === 'WITHDRAWN' && (

              <>

                <p>
                  <strong>Wycofał:</strong>{' '}
                  {doc.withdrawnByName
                    ?? `Użytkownik #${doc.withdrawnBy}`}
                </p>

                <p>
                  <strong>Data wycofania:</strong>{' '}
                  {formatDate(doc.withdrawnAt)}
                </p>

              </>

            )}

            {/* PRZYCISK SZCZEGÓŁÓW */}

            <div className="task-actions">

              <button
                type="button"
                onClick={() =>
                  toggleDetails(doc.documentId)
                }
              >
                {expandedDocumentId === doc.documentId
                  ? 'Ukryj szczegóły'
                  : 'Pokaż szczegóły'}
              </button>

            </div>

            {/* SZCZEGÓŁY AUDYTU */}

            {expandedDocumentId === doc.documentId && (

              <section className="task-history">

                <h4>Szczegóły dokumentu</h4>

                <p>
                  <strong>ID dokumentu:</strong>{' '}
                  {doc.documentId}
                </p>

                <p>
                  <strong>ID szpitala:</strong>{' '}
                  {doc.hospitalId}
                </p>

                <p>
                  <strong>ID osoby dodającej:</strong>{' '}
                  {doc.uploadedBy}
                </p>

                {doc.status === 'WITHDRAWN' && (

                  <>

                    <p>
                      <strong>ID osoby wycofującej:</strong>{' '}
                      {doc.withdrawnBy}
                    </p>

                    <p>
                      <strong>Powód wycofania:</strong>
                    </p>

                    <p>
                      {doc.withdrawalReason
                        ?? 'Nie podano powodu'}
                    </p>

                  </>

                )}

              </section>

            )}

          </article>

        ))
      }

    </section>
  )
}