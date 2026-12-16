import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { registrationsApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { formatDate, formatInstant, formatTime, statusBadgeClass } from '../utils/formatters';

export function UserDashboardPage() {
  const { user } = useAuth();
  const [registrations, setRegistrations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const loadRegistrations = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const data = await registrationsApi.myRegistrations();
      setRegistrations(Array.isArray(data) ? data : []);
    } catch (err) {
      setError(err.message || 'Unable to load your registrations.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadRegistrations();
  }, [loadRegistrations]);

  const stats = useMemo(() => {
    const total = registrations.length;
    const confirmed = registrations.filter((r) => r.registrationStatus === 'CONFIRMED').length;
    const cancelled = total - confirmed;
    return { total, confirmed, cancelled };
  }, [registrations]);

  return (
    <section className="section">
      <div className="container">
        <div className="section-head">
          <div>
            <span className="eyebrow">USER DASHBOARD</span>
            <h1>My Event Registrations</h1>
            <p>Signed in as {user?.email}</p>
          </div>
          <div className="head-actions">
            <button type="button" className="btn btn--ghost btn--sm" onClick={loadRegistrations} disabled={loading}>
              {loading ? 'Refreshing...' : '↻ Refresh'}
            </button>
            <Link to="/" className="btn btn--primary btn--sm">
              Browse Events
            </Link>
          </div>
        </div>

        <div className="kpi-grid kpi-grid--3">
          <div className="kpi-card">
            <span className="kpi-card__label">Total Registrations</span>
            <strong className="kpi-card__value">{stats.total}</strong>
          </div>
          <div className="kpi-card">
            <span className="kpi-card__label">Confirmed</span>
            <strong className="kpi-card__value kpi-card__value--success">{stats.confirmed}</strong>
          </div>
          <div className="kpi-card">
            <span className="kpi-card__label">Cancelled</span>
            <strong className="kpi-card__value">{stats.cancelled}</strong>
          </div>
        </div>

        {error && (
          <div className="alert alert--error" role="alert">
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <div className="skeleton-card" />
        ) : registrations.length === 0 ? (
          <div className="empty-state">
            <h3>No registrations yet</h3>
            <p>Explore open events and book your first seat in one click.</p>
            <Link to="/" className="btn btn--primary btn--sm">
              Discover Open Events
            </Link>
          </div>
        ) : (
          <div
            tabIndex={0}
            role="region"
            aria-labelledby="my-registrations-caption"
            className="table-wrapper"
          >
            <table className="data-table data-table--user">
              <caption id="my-registrations-caption" className="visually-hidden">
                List of your event registrations and statuses
              </caption>
              <thead>
                <tr>
                  <th>Event</th>
                  <th>Date &amp; Time</th>
                  <th>Venue</th>
                  <th>Booked At</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {registrations.map((reg) => (
                  <tr key={reg.id}>
                    <th>{reg.eventName}</th>
                    <td>
                      {formatDate(reg.eventDate)} · {formatTime(reg.eventTime)}
                    </td>
                    <td>{reg.venue}</td>
                    <td>{formatInstant(reg.registrationDate)}</td>
                    <td>
                      <span className={statusBadgeClass(reg.registrationStatus)}>
                        {reg.registrationStatus}
                      </span>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>
    </section>
  );
}
