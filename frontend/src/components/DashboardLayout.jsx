import './DashboardLayout.css'

// Nazwy ról użytkowników
const roleLabels = {
  DOCTOR: 'Lekarz',
  HEAD_DOCTOR: 'Ordynator',
  NURSE: 'Pielęgniarka',
  TECHNICIAN: 'Technik',
  ADMIN: 'Administrator'
}

// Nazwy paneli
const panelTitles = {
  DOCTOR: 'Panel lekarza',
  HEAD_DOCTOR: 'Panel ordynatora',
  NURSE: 'Panel pielęgniarki',
  TECHNICIAN: 'Panel technika',
  ADMIN: 'Panel administratora'
}

// Układ panelu pracownika
export default function DashboardLayout({
  user,
  activeHospital,
  activeSection,
  onSectionChange,
  onHospitalChange,
  onLogout,
  loading,
  children
}) {

  const hospitals = user.hospitals ?? []
  const role = activeHospital?.role

  const panelTitle =
    panelTitles[role] ?? 'Panel pracownika'

  // Dostęp do modułów lekarza
  const doctorAccess =
    role === 'DOCTOR' ||
    role === 'HEAD_DOCTOR'

  // Dostęp do modułu pacjentów
  const patientAccess = [
    'DOCTOR',
    'HEAD_DOCTOR',
    'NURSE',
    'ADMIN'
  ].includes(role)

  // Dostęp do audytu dokumentów
  const adminAccess = role === 'ADMIN'

  // Przełączenie sekcji menu
  function navigate(event, section) {
    event.preventDefault()
    onSectionChange(section)
  }

  return (
    <div className="dashboard">

      <aside className="sidebar">

        <h1 className="sidebar-brand">
          MediFlow
        </h1>

        <nav
          className="sidebar-nav"
          aria-label="Menu główne"
        >

          <a
            href="#dashboard"
            aria-current={
              activeSection === 'dashboard'
                ? 'page'
                : undefined
            }
            onClick={event =>
              navigate(event, 'dashboard')
            }
          >
            Pulpit
          </a>

          <a
            href="#tasks"
            aria-current={
              activeSection === 'tasks'
                ? 'page'
                : undefined
            }
            onClick={event =>
              navigate(event, 'tasks')
            }
          >
            Zadania
          </a>

          {patientAccess && (

            <a
              href="#patients"
              aria-current={
                activeSection === 'patients'
                  ? 'page'
                  : undefined
              }
              onClick={event =>
                navigate(event, 'patients')
              }
            >
              Pacjenci
            </a>

          )}

          {doctorAccess && (

            <a
              href="#calendar"
              aria-current={
                activeSection === 'calendar'
                  ? 'page'
                  : undefined
              }
              onClick={event =>
                navigate(event, 'calendar')
              }
            >
              Kalendarz
            </a>

          )}

          {/* AUDYT DOKUMENTÓW — TYLKO ADMINISTRATOR */}

          {adminAccess && (

            <a
              href="#document-audit"
              aria-current={
                activeSection === 'document-audit'
                  ? 'page'
                  : undefined
              }
              onClick={event =>
                navigate(event, 'document-audit')
              }
            >
              Audyt dokumentów
            </a>

          )}

        </nav>

        <div className="sidebar-bottom">

          <span>
            {user.username}
          </span>

          <button
            type="button"
            className="sidebar-logout"
            onClick={onLogout}
            disabled={loading}
          >
            {loading
              ? 'Wylogowywanie...'
              : 'Wyloguj'}
          </button>

        </div>

      </aside>

      <main className="dashboard-content">

        <header className="dashboard-header">

          <h2>
            {panelTitle}
          </h2>

          <p>
            <strong>Szpital:</strong>{' '}
            {activeHospital?.hospitalName ??
              'Brak przypisanego szpitala'}
          </p>

          <p>
            <strong>Rola:</strong>{' '}
            {roleLabels[role] ?? role ?? 'Brak'}
          </p>

          {hospitals.length > 1 && (

            <select
              value={activeHospital?.hospitalId ?? ''}
              onChange={event =>
                onHospitalChange(
                  Number(event.target.value)
                )
              }
              aria-label="Wybierz szpital"
            >

              {hospitals.map(hospital => (

                <option
                  key={hospital.hospitalId}
                  value={hospital.hospitalId}
                >
                  {hospital.hospitalName}
                </option>

              ))}

            </select>

          )}

        </header>

        {children}

      </main>

    </div>
  )
}