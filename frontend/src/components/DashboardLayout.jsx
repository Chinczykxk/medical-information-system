import './DashboardLayout.css'


const roleLabels = {
  DOCTOR: 'Lekarz',
  HEAD_DOCTOR: 'Ordynator',
  NURSE: 'Pielęgniarka',
  TECHNICIAN: 'Technik',
  ADMIN: 'Administrator'
}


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
  onHospitalChange,
  onLogout,
  loading,
  children
}) {
  const hospitals = user.hospitals ?? []
  const role = activeHospital?.role

  const panelTitle =
    panelTitles[role] ?? 'Panel pracownika'

  // Ordynator ma dostęp do modułów lekarza
  const doctorAccess =
    role === 'DOCTOR' ||
    role === 'HEAD_DOCTOR'

  return (
    <div className="dashboard">

      <aside className="sidebar">

        <h1 className="sidebar-brand">
          MediFlow
        </h1>

        <nav className="sidebar-nav">

          <a href="#dashboard">
            Pulpit
          </a>

          <a href="#tasks">
            Zadania
          </a>

          {doctorAccess && (
            <>
              <a href="#patients">
                Pacjenci
              </a>

              <a href="#calendar">
                Kalendarz
              </a>
            </>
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