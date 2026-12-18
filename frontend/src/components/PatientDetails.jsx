import RecommendationPanel from './RecommendationPanel'
import { useEffect, useState } from 'react'
import { apiRequest, getCsrfToken } from '../api/request'

// Nazwy statusów hospitalizacji
const statusLabels = {
  ON_WARD: 'Na oddziale',
  IN_TRANSPORT: 'W transporcie',
  ON_EXAMINATION: 'Na badaniu',
  DISCHARGED: 'Wypisany'
}

// Rodzaje dokumentów medycznych
const documentTypeLabels = {
  LAB_RESULT: 'Wyniki badań',
  DISCHARGE_SUMMARY: 'Karta wypisowa',
  MEDICAL_REPORT: 'Raport medyczny',
  OTHER: 'Inny dokument'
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

// Formatowanie wielkości pliku
function formatFileSize(bytes) {
  if (bytes < 1024) {
    return `${bytes} B`
  }

  if (bytes < 1024 * 1024) {
    return `${(bytes / 1024).toFixed(1)} KB`
  }

  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`
}

// Karta pacjenta i historia jego hospitalizacji
export default function PatientDetails({
  hospitalId,
  patientId,
  role,
  onBack
}) {

  // Uprawnienia do dokumentacji sprawdza również backend
  const canManageDocuments =
    role === 'DOCTOR' || role === 'HEAD_DOCTOR'

  const [patient, setPatient] = useState(null)
  const [stays, setStays] = useState([])

  // Historia lokalizacji
  const [selectedStayId, setSelectedStayId] = useState(null)
  const [locations, setLocations] = useState([])

  // Dokumentacja medyczna
  const [selectedDocumentStayId, setSelectedDocumentStayId] = useState(null)
  const [documents, setDocuments] = useState([])
  const [documentsLoading, setDocumentsLoading] = useState(false)
  const [documentsError, setDocumentsError] = useState('')

  // Formularz dodawania dokumentu
  const [documentTitle, setDocumentTitle] = useState('')
  const [documentType, setDocumentType] = useState('LAB_RESULT')
  const [visibleToPatient, setVisibleToPatient] = useState(true)
  const [selectedFile, setSelectedFile] = useState(null)
  const [fileInputKey, setFileInputKey] = useState(0)

  const [uploading, setUploading] = useState(false)
  const [uploadError, setUploadError] = useState('')
  const [uploadSuccess, setUploadSuccess] = useState('')

  // Wycofywanie dokumentów
  const [withdrawDocumentId, setWithdrawDocumentId] = useState(null)
  const [withdrawReason, setWithdrawReason] = useState('')
  const [withdrawing, setWithdrawing] = useState(false)
  const [withdrawError, setWithdrawError] = useState('')
  const [withdrawSuccess, setWithdrawSuccess] = useState('')

  // Pozostałe stany
  const [loading, setLoading] = useState(true)
  const [locationsLoading, setLocationsLoading] = useState(false)

  const [error, setError] = useState('')
  const [locationsError, setLocationsError] = useState('')

  // Pobranie danych pacjenta i hospitalizacji
  useEffect(() => {

    const controller = new AbortController()

    setPatient(null)
    setStays([])
    setSelectedStayId(null)
    setSelectedDocumentStayId(null)
    setLocations([])
    setDocuments([])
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

        if (
          err.name !== 'AbortError' &&
          !controller.signal.aborted
        ) {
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

  // Pobranie dokumentów wybranej hospitalizacji
  useEffect(() => {

    if (!canManageDocuments || selectedDocumentStayId === null) {
      setDocuments([])
      setDocumentsError('')
      setDocumentsLoading(false)
      return
    }

    const controller = new AbortController()

    setDocuments([])
    setDocumentsError('')
    setDocumentsLoading(true)

    apiRequest(
      `/api/hospitals/${hospitalId}/patients/${patientId}/documents?hospitalStayId=${selectedDocumentStayId}`,
      { signal: controller.signal }
    )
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

  }, [hospitalId, patientId, selectedDocumentStayId, canManageDocuments])

  // Odświeżenie listy dokumentów
  async function refreshDocuments(stayId) {

    const data = await apiRequest(
      `/api/hospitals/${hospitalId}/patients/${patientId}/documents?hospitalStayId=${stayId}`
    )

    if (!Array.isArray(data)) {
      throw new Error('Nieprawidłowa lista dokumentów.')
    }

    setDocuments(data)
  }

  // Otwarcie lub zamknięcie historii lokalizacji
  function toggleLocations(stayId) {

    setSelectedStayId(current =>
      current === stayId ? null : stayId
    )
  }

  // Otwarcie lub zamknięcie dokumentacji hospitalizacji
  function toggleDocuments(stayId) {

    if (!canManageDocuments || uploading || withdrawing) {
      return
    }

    setSelectedDocumentStayId(current =>
      current === stayId ? null : stayId
    )

    // Wyczyszczenie formularza dodawania
    setDocumentTitle('')
    setDocumentType('LAB_RESULT')
    setVisibleToPatient(true)
    setSelectedFile(null)
    setFileInputKey(current => current + 1)
    setUploadError('')
    setUploadSuccess('')

    // Wyczyszczenie formularza wycofywania
    setWithdrawDocumentId(null)
    setWithdrawReason('')
    setWithdrawError('')
    setWithdrawSuccess('')
  }

  // Dodanie dokumentu medycznego
  async function uploadDocument(event) {

    event.preventDefault()

    if (!canManageDocuments) {
      return
    }

    setUploadError('')
    setUploadSuccess('')

    if (
      selectedDocumentStayId === null ||
      !documentTitle.trim() ||
      !selectedFile
    ) {
      setUploadError('Uzupełnij tytuł i wybierz dokument.')
      return
    }

    // Sprawdzenie wielkości pliku
    if (
      selectedFile.size === 0 ||
      selectedFile.size > 10 * 1024 * 1024
    ) {
      setUploadError('Plik musi mieć rozmiar od 1 bajta do 10 MB.')
      return
    }

    // Sprawdzenie rozszerzenia
    const extension = selectedFile.name
      .split('.')
      .pop()
      .toLowerCase()

    if (!['pdf', 'jpg', 'jpeg', 'png'].includes(extension)) {
      setUploadError('Dozwolone są pliki PDF, JPG i PNG.')
      return
    }

    setUploading(true)

    try {

      // Pobranie tokenu zabezpieczającego CSRF
      const csrfToken = await getCsrfToken()

      // Przygotowanie formularza multipart
      const formData = new FormData()

      formData.append('hospitalStayId', selectedDocumentStayId)
      formData.append('title', documentTitle.trim())
      formData.append('documentType', documentType)
      formData.append(
        'visibleToPatient',
        String(visibleToPatient)
      )
      formData.append('file', selectedFile)

      // Wysłanie dokumentu do Spring Boot
      const response = await fetch(
        `/api/hospitals/${hospitalId}/patients/${patientId}/documents`,
        {
          method: 'POST',
          credentials: 'same-origin',
          headers: {
            'X-XSRF-TOKEN': csrfToken
          },
          body: formData
        }
      )

      if (!response.ok) {
        throw new Error(
          `Nie udało się dodać dokumentu. Kod: ${response.status}`
        )
      }

      const result = await response.json()

      setUploadSuccess(
        `Dokument został dodany. ID: ${result.documentId}`
      )

      // Wyczyszczenie formularza
      setDocumentTitle('')
      setDocumentType('LAB_RESULT')
      setVisibleToPatient(true)
      setSelectedFile(null)
      setFileInputKey(current => current + 1)

      // Odświeżenie listy dokumentów
      await refreshDocuments(selectedDocumentStayId)

    } catch (err) {

      setUploadError(err.message)

    } finally {

      setUploading(false)

    }
  }

  // Otwarcie formularza wycofywania dokumentu
  function startWithdrawal(documentId) {

    setWithdrawDocumentId(documentId)
    setWithdrawReason('')
    setWithdrawError('')
    setWithdrawSuccess('')
  }

  // Zamknięcie formularza wycofywania
  function cancelWithdrawal() {

    if (withdrawing) {
      return
    }

    setWithdrawDocumentId(null)
    setWithdrawReason('')
    setWithdrawError('')
  }

  // Wycofanie dokumentu z podaniem powodu
  async function withdrawDocument(documentId) {

    if (!canManageDocuments) {
      return
    }

    setWithdrawError('')
    setWithdrawSuccess('')

    const reason = withdrawReason.trim()

    // Sprawdzenie powodu wycofania
    if (!reason) {
      setWithdrawError('Podaj powód wycofania dokumentu.')
      return
    }

    if (reason.length > 500) {
      setWithdrawError('Powód nie może przekraczać 500 znaków.')
      return
    }

    setWithdrawing(true)

    try {

      // Żądanie wycofania dokumentu
      await apiRequest(
        `/api/hospitals/${hospitalId}/patients/${patientId}/documents/${documentId}/withdraw`,
        {
          method: 'POST',
          body: {
            reason
          }
        }
      )

      // Zamknięcie formularza
      setWithdrawDocumentId(null)
      setWithdrawReason('')

      setWithdrawSuccess(
        `Dokument #${documentId} został wycofany.`
      )

      // Usunięcie dokumentu z aktualnej listy
      setDocuments(current =>
        current.filter(doc => doc.id !== documentId)
      )

    } catch (err) {

      setWithdrawError(
        err.message || 'Nie udało się wycofać dokumentu.'
      )

    } finally {

      setWithdrawing(false)

    }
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
          {/* INFORMACJE O PACJENCIE */}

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

          {/* HISTORIA HOSPITALIZACJI */}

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

              {/* PRZYCISKI HOSPITALIZACJI */}

              <div className="task-actions">

                <button
                  type="button"
                  onClick={() => toggleLocations(stay.id)}
                >
                  {selectedStayId === stay.id
                    ? 'Ukryj historię lokalizacji'
                    : 'Historia lokalizacji'}
                </button>

                {canManageDocuments && (
                  <button
                    type="button"
                    onClick={() => toggleDocuments(stay.id)}
                    disabled={uploading || withdrawing}
                  >
                    {selectedDocumentStayId === stay.id
                      ? 'Ukryj dokumentację'
                      : 'Dokumentacja medyczna'}
                  </button>
                )}

              </div>

              {/* HISTORIA LOKALIZACJI */}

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

                    )}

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

                    )}

                </section>

              )}
            {/* ZALECENIA LEKARSKIE */}

            {canManageDocuments && (
              <RecommendationPanel
                hospitalId={hospitalId}
                patientId={patientId}
                hospitalStayId={stay.id}
              />
            )}
              {/* DOKUMENTACJA MEDYCZNA */}

              {canManageDocuments && selectedDocumentStayId === stay.id && (

                <section className="task-history">

                  <h4>Dokumentacja medyczna</h4>

                  {/* KOMUNIKATY */}

                  {withdrawSuccess && (
                    <p
                      className="task-success"
                      role="status"
                    >
                      {withdrawSuccess}
                    </p>
                  )}

                  {/* LISTA DOKUMENTÓW */}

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
                        Brak aktywnych dokumentów przypisanych
                        do tej hospitalizacji.
                      </p>

                    )}

                  {!documentsLoading &&
                    documents.map(doc => (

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
                          <strong>Plik:</strong>{' '}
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

                        <p>
                          <strong>Widoczny dla pacjenta:</strong>{' '}
                          {doc.visibleToPatient ? 'Tak' : 'Nie'}
                        </p>

                        {/* PRZYCISK WYCOFANIA */}

                        {withdrawDocumentId !== doc.id && (

                          <div className="task-actions">

                            <button
                              type="button"
                              onClick={() => startWithdrawal(doc.id)}
                              disabled={withdrawing || uploading}
                            >
                              Wycofaj dokument
                            </button>

                          </div>

                        )}

                        {/* FORMULARZ WYCOFANIA */}

                        {withdrawDocumentId === doc.id && (

                          <div className="task-form">

                            <h4>Wycofanie dokumentu</h4>

                            <p>
                              Dokument zostanie ukryty przed
                              pacjentem, ale pozostanie
                              w historii systemu.
                            </p>

                            <label
                              htmlFor={`withdraw-reason-${doc.id}`}
                            >
                              Powód wycofania
                            </label>

                            <textarea
                              id={`withdraw-reason-${doc.id}`}
                              value={withdrawReason}
                              maxLength={500}
                              rows={4}
                              disabled={withdrawing}
                              onChange={event =>
                                setWithdrawReason(event.target.value)
                              }
                              placeholder="Np. Dokument przypisany do niewłaściwego pacjenta"
                            />

                            <p>
                              {withdrawReason.length}/500 znaków
                            </p>

                            {withdrawError && (
                              <p
                                className="error"
                                role="alert"
                              >
                                {withdrawError}
                              </p>
                            )}

                            <div className="task-actions">

                              <button
                                type="button"
                                disabled={
                                  withdrawing ||
                                  !withdrawReason.trim()
                                }
                                onClick={() =>
                                  withdrawDocument(doc.id)
                                }
                              >
                                {withdrawing
                                  ? 'Wycofywanie...'
                                  : 'Potwierdź wycofanie'}
                              </button>

                              <button
                                type="button"
                                disabled={withdrawing}
                                onClick={cancelWithdrawal}
                              >
                                Anuluj
                              </button>

                            </div>

                          </div>

                        )}

                      </article>

                    ))}

                  {/* FORMULARZ DODAWANIA DOKUMENTU */}

                  <form
                    className="task-form"
                    onSubmit={uploadDocument}
                  >

                    <h4>Dodaj dokument medyczny</h4>

                    <label htmlFor={`title-${stay.id}`}>
                      Tytuł dokumentu
                    </label>

                    <input
                      id={`title-${stay.id}`}
                      type="text"
                      maxLength={200}
                      value={documentTitle}
                      disabled={uploading || withdrawing}
                      onChange={event =>
                        setDocumentTitle(event.target.value)
                      }
                      placeholder="Np. Wyniki badań krwi"
                      required
                    />

                    <label htmlFor={`type-${stay.id}`}>
                      Rodzaj dokumentu
                    </label>

                    <select
                      id={`type-${stay.id}`}
                      value={documentType}
                      disabled={uploading || withdrawing}
                      onChange={event =>
                        setDocumentType(event.target.value)
                      }
                    >

                      <option value="LAB_RESULT">
                        Wyniki badań
                      </option>

                      <option value="DISCHARGE_SUMMARY">
                        Karta wypisowa
                      </option>

                      <option value="MEDICAL_REPORT">
                        Raport medyczny
                      </option>

                      <option value="OTHER">
                        Inny dokument
                      </option>

                    </select>

                    <label htmlFor={`file-${stay.id}`}>
                      Plik PDF, JPG lub PNG (maks. 10 MB)
                    </label>

                    <input
                      key={fileInputKey}
                      id={`file-${stay.id}`}
                      type="file"
                      accept=".pdf,.jpg,.jpeg,.png"
                      disabled={uploading || withdrawing}
                      onChange={event =>
                        setSelectedFile(
                          event.target.files?.[0] ?? null
                        )
                      }
                      required
                    />

                    <label
                      style={{
                        display: 'flex',
                        alignItems: 'center',
                        gap: '10px'
                      }}
                    >

                      <input
                        type="checkbox"
                        checked={visibleToPatient}
                        disabled={uploading || withdrawing}
                        onChange={event =>
                          setVisibleToPatient(event.target.checked)
                        }
                        style={{
                          width: 'auto'
                        }}
                      />

                      Widoczny dla pacjenta

                    </label>

                    {uploadError && (
                      <p className="error" role="alert">
                        {uploadError}
                      </p>
                    )}

                    {uploadSuccess && (
                      <p className="task-success" role="status">
                        {uploadSuccess}
                      </p>
                    )}

                    <button
                      type="submit"
                      disabled={uploading || withdrawing}
                    >
                      {uploading
                        ? 'Dodawanie dokumentu...'
                        : 'Dodaj dokument'}
                    </button>

                  </form>

                </section>

              )}

            </article>

          ))}

        </>

      )}

    </section>
  )
}
