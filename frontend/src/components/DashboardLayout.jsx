
import './DashboardLayout.css'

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

  const panelTitle = {
    DOCTOR: 'Panel lekarza',
    NURSE: 'Panel pielęgniarki',
    TECHNICIAN: 'Panel technika',
    ADMIN: 'Panel administratora'
  }[role] ?? 'Panel pracownika'

  return (
    <div className="dashboard">

      <aside className="sidebar">
        <h1 className="sidebar-brand">MediFlow</h1>

        <nav className="sidebar-nav">
          <a href="#dashboard">Pulpit</a>
          <a href="#tasks">Zadania</a>

          {role === 'DOCTOR' && (
            <>
              <a href="#patients">Pacjenci</a>
              <a href="#calendar">Kalendarz</a>
            </>
          )}
        </nav>

        <div className="sidebar-bottom">
          <span>{user.username}</span>

          <button
            type="button"
            className="sidebar-logout"
            onClick={onLogout}
            disabled={loading}
          >
            {loading ? 'Wylogowywanie...' : 'Wyloguj'}
          </button>
        </div>
      </aside>

      <main className="dashboard-content">

        <header className="dashboard-header">
          <h2>{panelTitle}</h2>

          <p>
            <strong>Szpital:</strong>{' '}
            {activeHospital?.hospitalName ?? 'Brak przypisanego szpitala'}
          </p>

          <p>
            <strong>Rola:</strong> {role ?? 'Brak'}
          </p>

          {hospitals.length > 1 && (
            <select
              value={activeHospital?.hospitalId ?? ''}
              onChange={event =>
                onHospitalChange(Number(event.target.value))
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
