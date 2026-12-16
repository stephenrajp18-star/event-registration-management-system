import { useCallback, useEffect, useState } from 'react';
import { eventsApi, organizerApi } from '../api/client';
import { ModalDialog } from '../components/ModalDialog';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { capacityPercent, formatDate, formatInstant, formatTime, statusBadgeClass } from '../utils/formatters';

const EMPTY_FORM = {
  eventName: '',
  description: '',
  eventDate: '',
  eventTime: '10:00',
  venue: '',
  maximumCapacity: 50,
  status: 'OPEN',
};

const EDITABLE_STATUSES = ['OPEN', 'UPCOMING', 'FULL', 'CANCELLED', 'COMPLETED'];

export function OrganizerDashboardPage() {
  const { user } = useAuth();
  const { notify } = useToast();

  const [dashboard, setDashboard] = useState(null);
  const [events, setEvents] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  // Create / Edit modal state
  const [formOpen, setFormOpen] = useState(false);
  const [editingEvent, setEditingEvent] = useState(null);
  const [formState, setFormState] = useState(EMPTY_FORM);
  const [saving, setSaving] = useState(false);
  const [formError, setFormError] = useState('');

  // Attendees modal state
  const [attendeesEvent, setAttendeesEvent] = useState(null);
  const [attendees, setAttendees] = useState([]);
  const [attendeesLoading, setAttendeesLoading] = useState(false);

  // Delete confirmation modal state
  const [deletingEvent, setDeletingEvent] = useState(null);
  const [deleteError, setDeleteError] = useState('');
  const [deleting, setDeleting] = useState(false);

  const loadOrganizerData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [dashData, eventsData] = await Promise.all([
        organizerApi.dashboard(),
        organizerApi.events(),
      ]);
      setDashboard(dashData);
      setEvents(Array.isArray(eventsData) ? eventsData : []);
    } catch (err) {
      setError(err.message || 'Unable to load organizer dashboard.');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadOrganizerData();
  }, [loadOrganizerData]);

  const openCreateModal = () => {
    setEditingEvent(null);
    setFormState(EMPTY_FORM);
    setFormError('');
    setFormOpen(true);
  };

  const openEditModal = (ev) => {
    setEditingEvent(ev);
    setFormState({
      eventName: ev.eventName || '',
      description: ev.description || '',
      eventDate: ev.eventDate || '',
      eventTime: String(ev.eventTime || '10:00').slice(0, 5),
      venue: ev.venue || '',
      maximumCapacity: ev.maximumCapacity || 1,
      status: ev.status || 'OPEN',
    });
    setFormError('');
    setFormOpen(true);
  };

  const handleSaveEvent = async (e) => {
    e.preventDefault();
    setFormError('');
    setSaving(true);

    const payload = {
      eventName: formState.eventName.trim(),
      description: formState.description.trim(),
      eventDate: formState.eventDate,
      eventTime: formState.eventTime.length === 5 ? `${formState.eventTime}:00` : formState.eventTime,
      venue: formState.venue.trim(),
      maximumCapacity: Number(formState.maximumCapacity),
      ...(editingEvent ? { status: formState.status } : {}),
    };

    try {
      if (editingEvent) {
        await eventsApi.update(editingEvent.id, payload);
        notify('Event updated successfully.', 'success');
      } else {
        await eventsApi.create(payload);
        notify('Event created and opened for registration!', 'success');
      }
      setFormOpen(false);
      await loadOrganizerData();
    } catch (err) {
      setFormError(err.message || 'Failed to save event.');
    } finally {
      setSaving(false);
    }
  };

  const openAttendees = async (ev) => {
    setAttendeesEvent(ev);
    setAttendees([]);
    setAttendeesLoading(true);
    try {
      const data = await organizerApi.eventRegistrations(ev.id);
      setAttendees(Array.isArray(data) ? data : []);
    } catch (err) {
      notify(err.message || 'Unable to load attendees.', 'error');
    } finally {
      setAttendeesLoading(false);
    }
  };

  const openDeleteModal = (ev) => {
    setDeletingEvent(ev);
    setDeleteError('');
  };

  const confirmDelete = async () => {
    if (!deletingEvent) return;
    setDeleting(true);
    setDeleteError('');
    try {
      await eventsApi.remove(deletingEvent.id);
      notify(`Deleted "${deletingEvent.eventName}".`, 'success');
      setDeletingEvent(null);
      await loadOrganizerData();
    } catch (err) {
      setDeleteError(err.message || 'Could not delete event.');
    } finally {
      setDeleting(false);
    }
  };

  const cancelEventInstead = async () => {
    if (!deletingEvent) return;
    setDeleting(true);
    try {
      await eventsApi.update(deletingEvent.id, {
        eventName: deletingEvent.eventName,
        description: deletingEvent.description,
        eventDate: deletingEvent.eventDate,
        eventTime: deletingEvent.eventTime,
        venue: deletingEvent.venue,
        maximumCapacity: deletingEvent.maximumCapacity,
        status: 'CANCELLED',
      });
      notify(`Marked "${deletingEvent.eventName}" as CANCELLED.`, 'info');
      setDeletingEvent(null);
      await loadOrganizerData();
    } catch (err) {
      setDeleteError(err.message || 'Failed to cancel event.');
    } finally {
      setDeleting(false);
    }
  };

  return (
    <section className="section">
      <div className="container">
        <div className="section-head">
          <div>
            <span className="eyebrow">ORGANIZER STUDIO</span>
            <h1>Manage Events &amp; Registrations</h1>
            <p>Organizer: {user?.email}</p>
          </div>
          <div className="head-actions">
            <button type="button" className="btn btn--ghost btn--sm" onClick={loadOrganizerData} disabled={loading}>
              {loading ? 'Refreshing...' : '↻ Refresh'}
            </button>
            <button type="button" className="btn btn--primary btn--sm" onClick={openCreateModal}>
              + Create Event
            </button>
          </div>
        </div>

        {dashboard && (
          <div className="kpi-grid">
            <div className="kpi-card">
              <span className="kpi-card__label">Total Events</span>
              <strong className="kpi-card__value">{dashboard.totalEvents}</strong>
            </div>
            <div className="kpi-card">
              <span className="kpi-card__label">Open</span>
              <strong className="kpi-card__value kpi-card__value--success">{dashboard.openEvents}</strong>
            </div>
            <div className="kpi-card">
              <span className="kpi-card__label">Full</span>
              <strong className="kpi-card__value kpi-card__value--warn">{dashboard.fullEvents}</strong>
            </div>
            <div className="kpi-card">
              <span className="kpi-card__label">Total Bookings</span>
              <strong className="kpi-card__value">{dashboard.totalRegistrations}</strong>
            </div>
            <div className="kpi-card">
              <span className="kpi-card__label">Seats Available</span>
              <strong className="kpi-card__value">{dashboard.totalAvailableSeats}</strong>
            </div>
          </div>
        )}

        {error && (
          <div className="alert alert--error" role="alert">
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <div className="skeleton-card" />
        ) : events.length === 0 ? (
          <div className="empty-state">
            <h3>No events created yet</h3>
            <p>Create your first event with a capacity limit to start accepting registrations.</p>
            <button type="button" className="btn btn--primary btn--sm" onClick={openCreateModal}>
              + Create First Event
            </button>
          </div>
        ) : (
          <div
            tabIndex={0}
            role="region"
            aria-labelledby="organizer-events-caption"
            className="table-wrapper"
          >
            <table className="data-table data-table--organizer">
              <caption id="organizer-events-caption" className="visually-hidden">
                Events created by you and their registration controls
              </caption>
              <thead>
                <tr>
                  <th>Event</th>
                  <th>Date &amp; Venue</th>
                  <th>Capacity</th>
                  <th>Status</th>
                  <th>Actions</th>
                </tr>
              </thead>
              <tbody>
                {events.map((ev) => (
                  <tr key={ev.id}>
                    <th>{ev.eventName}</th>
                    <td>
                      <div>{formatDate(ev.eventDate)} · {formatTime(ev.eventTime)}</div>
                      <small className="muted">{ev.venue}</small>
                    </td>
                    <td>
                      <div>
                        <strong>{ev.currentRegistrations}</strong> / {ev.maximumCapacity} ({capacityPercent(ev)}%)
                      </div>
                      <small className="muted">{ev.availableSeats} seats left</small>
                    </td>
                    <td>
                      <span className={statusBadgeClass(ev.status)}>{ev.status}</span>
                    </td>
                    <td>
                      <div className="table-actions">
                        <button type="button" className="btn btn--ghost btn--xs" onClick={() => openAttendees(ev)}>
                          Attendees
                        </button>
                        <button type="button" className="btn btn--ghost btn--xs" onClick={() => openEditModal(ev)}>
                          Edit
                        </button>
                        <button type="button" className="btn btn--danger-ghost btn--xs" onClick={() => openDeleteModal(ev)}>
                          Delete
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </div>

      {/* Create / Edit Event Modal */}
      <ModalDialog
        open={formOpen}
        title={editingEvent ? `Edit: ${editingEvent.eventName}` : 'Create New Event'}
        onClose={() => setFormOpen(false)}
      >
        {formError && (
          <div className="alert alert--error" role="alert">
            <span>{formError}</span>
          </div>
        )}
        <form className="form" onSubmit={handleSaveEvent}>
          <div className="field">
            <label htmlFor="ev-name">Event Name</label>
            <input
              id="ev-name"
              type="text"
              className="input"
              minLength={3}
              maxLength={150}
              required
              value={formState.eventName}
              onChange={(e) => setFormState((s) => ({ ...s, eventName: e.target.value }))}
            />
          </div>

          <div className="field">
            <label htmlFor="ev-desc">Description</label>
            <textarea
              id="ev-desc"
              className="input textarea"
              rows={3}
              minLength={5}
              maxLength={2000}
              required
              value={formState.description}
              onChange={(e) => setFormState((s) => ({ ...s, description: e.target.value }))}
            />
          </div>

          <div className="form-row">
            <div className="field">
              <label htmlFor="ev-date">Event Date</label>
              <input
                id="ev-date"
                type="date"
                className="input"
                required
                value={formState.eventDate}
                onChange={(e) => setFormState((s) => ({ ...s, eventDate: e.target.value }))}
              />
            </div>
            <div className="field">
              <label htmlFor="ev-time">Event Time</label>
              <input
                id="ev-time"
                type="time"
                className="input"
                required
                value={formState.eventTime}
                onChange={(e) => setFormState((s) => ({ ...s, eventTime: e.target.value }))}
              />
            </div>
          </div>

          <div className="form-row">
            <div className="field">
              <label htmlFor="ev-venue">Venue</label>
              <input
                id="ev-venue"
                type="text"
                className="input"
                minLength={2}
                maxLength={250}
                required
                value={formState.venue}
                onChange={(e) => setFormState((s) => ({ ...s, venue: e.target.value }))}
              />
            </div>
            <div className="field">
              <label htmlFor="ev-cap">Maximum Capacity</label>
              <input
                id="ev-cap"
                type="number"
                className="input"
                min={editingEvent ? editingEvent.currentRegistrations || 1 : 1}
                max={100000}
                required
                value={formState.maximumCapacity}
                onChange={(e) => setFormState((s) => ({ ...s, maximumCapacity: e.target.value }))}
              />
            </div>
          </div>

          {editingEvent && (
            <div className="field">
              <label htmlFor="ev-status">Event Status</label>
              <select
                id="ev-status"
                className="input select"
                value={formState.status}
                onChange={(e) => setFormState((s) => ({ ...s, status: e.target.value }))}
              >
                {EDITABLE_STATUSES.map((st) => (
                  <option key={st} value={st}>
                    {st}
                  </option>
                ))}
              </select>
            </div>
          )}

          <div className="modal-actions">
            <button type="button" className="btn btn--ghost" onClick={() => setFormOpen(false)}>
              Cancel
            </button>
            <button type="submit" className="btn btn--primary" disabled={saving}>
              {saving ? 'Saving...' : editingEvent ? 'Save Changes' : 'Create Event'}
            </button>
          </div>
        </form>
      </ModalDialog>

      {/* Attendees Modal */}
      <ModalDialog
        open={Boolean(attendeesEvent)}
        title={attendeesEvent ? `Attendees — ${attendeesEvent.eventName}` : 'Attendees'}
        onClose={() => setAttendeesEvent(null)}
        maxWidth="760px"
      >
        {attendeesLoading ? (
          <div className="skeleton-card" />
        ) : attendees.length === 0 ? (
          <div className="empty-state">
            <h3>No registrations yet</h3>
            <p>Once users register for this event, their details will appear here.</p>
          </div>
        ) : (
          <div
            tabIndex={0}
            role="region"
            aria-labelledby="attendees-table-caption"
            className="table-wrapper"
          >
            <table className="data-table data-table--attendees">
              <caption id="attendees-table-caption" className="visually-hidden">
                Registered attendees for {attendeesEvent?.eventName}
              </caption>
              <thead>
                <tr>
                  <th>Name</th>
                  <th>Email</th>
                  <th>Registered At</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {attendees.map((reg) => (
                  <tr key={reg.id}>
                    <th>{reg.userName}</th>
                    <td>{reg.userEmail}</td>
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
      </ModalDialog>

      {/* Delete Confirmation Modal */}
      <ModalDialog
        open={Boolean(deletingEvent)}
        title="Delete Event?"
        onClose={() => setDeletingEvent(null)}
        maxWidth="480px"
      >
        {deletingEvent && (
          <div>
            <p>
              Are you sure you want to delete <strong>{deletingEvent.eventName}</strong>?
            </p>
            {deleteError && (
              <div className="alert alert--error" role="alert">
                <span>{deleteError}</span>
              </div>
            )}
            <div className="modal-actions">
              <button type="button" className="btn btn--ghost" autoFocus onClick={() => setDeletingEvent(null)}>
                Keep Event
              </button>
              {deleteError && deletingEvent.status !== 'CANCELLED' && (
                <button type="button" className="btn btn--secondary" disabled={deleting} onClick={cancelEventInstead}>
                  Mark as CANCELLED
                </button>
              )}
              <button type="button" className="btn btn--danger" disabled={deleting} onClick={confirmDelete}>
                {deleting ? 'Deleting...' : 'Delete'}
              </button>
            </div>
          </div>
        )}
      </ModalDialog>
    </section>
  );
}
