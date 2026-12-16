import { useCallback, useEffect, useMemo, useState } from 'react';
import { Link, useLocation } from 'react-router-dom';
import { eventsApi, registrationsApi } from '../api/client';
import { EventCard } from '../components/EventCard';
import { ModalDialog } from '../components/ModalDialog';
import { useAuth } from '../context/AuthContext';
import { useToast } from '../context/ToastContext';
import { capacityPercent, formatDate, formatTime, statusBadgeClass } from '../utils/formatters';

const STATUS_FILTERS = ['ALL', 'OPEN', 'FULL', 'UPCOMING', 'CANCELLED', 'COMPLETED'];

export function HomePage() {
  const { isAuthenticated, isUser, isOrganizer } = useAuth();
  const { notify } = useToast();
  const location = useLocation();

  const [events, setEvents] = useState([]);
  const [myRegistrationIds, setMyRegistrationIds] = useState(new Set());
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [search, setSearch] = useState('');
  const [statusFilter, setStatusFilter] = useState('ALL');
  const [sortBy, setSortBy] = useState('date');
  const [selectedEvent, setSelectedEvent] = useState(null);
  const [registeringId, setRegisteringId] = useState(null);

  const loadData = useCallback(async () => {
    setLoading(true);
    setError('');
    try {
      const [eventsData, myRegs] = await Promise.all([
        eventsApi.list(),
        isUser ? registrationsApi.myRegistrations().catch(() => []) : Promise.resolve([]),
      ]);
      setEvents(Array.isArray(eventsData) ? eventsData : []);
      const ids = new Set(
        (Array.isArray(myRegs) ? myRegs : [])
          .filter((r) => r.registrationStatus === 'CONFIRMED')
          .map((r) => r.eventId)
      );
      setMyRegistrationIds(ids);
    } catch (err) {
      setError(err.message || 'Failed to load events.');
    } finally {
      setLoading(false);
    }
  }, [isUser]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  useEffect(() => {
    const target = location.state?.scrollTo;
    if (target) {
      setTimeout(() => {
        document.getElementById(target)?.scrollIntoView({ behavior: 'smooth', block: 'start' });
      }, 60);
    }
  }, [location.state]);

  const metrics = useMemo(() => {
    const total = events.length;
    const open = events.filter((e) => e.status === 'OPEN').length;
    const seatsLeft = events.reduce((sum, e) => sum + (e.status === 'OPEN' ? e.availableSeats : 0), 0);
    const totalBooked = events.reduce((sum, e) => sum + (e.currentRegistrations || 0), 0);
    return { total, open, seatsLeft, totalBooked };
  }, [events]);

  const filteredEvents = useMemo(() => {
    const q = search.trim().toLowerCase();
    const list = events.filter((ev) => {
      if (statusFilter !== 'ALL' && ev.status !== statusFilter) return false;
      if (!q) return true;
      return (
        ev.eventName?.toLowerCase().includes(q) ||
        ev.venue?.toLowerCase().includes(q) ||
        ev.description?.toLowerCase().includes(q)
      );
    });

    return [...list].sort((a, b) => {
      if (sortBy === 'seats') return (b.availableSeats || 0) - (a.availableSeats || 0);
      if (sortBy === 'filling') return capacityPercent(b) - capacityPercent(a);
      return `${a.eventDate || ''} ${a.eventTime || ''}`.localeCompare(`${b.eventDate || ''} ${b.eventTime || ''}`);
    });
  }, [events, search, statusFilter, sortBy]);

  const handleRegister = async (event) => {
    if (!isUser) return;
    setRegisteringId(event.id);
    try {
      await registrationsApi.registerForEvent(event.id);
      notify(`Confirmed! You are registered for "${event.eventName}".`, 'success');
      const freshEvent = await eventsApi.getById(event.id);
      setEvents((prev) => prev.map((e) => (e.id === event.id ? freshEvent : e)));
      setMyRegistrationIds((prev) => new Set([...prev, event.id]));
      if (selectedEvent?.id === event.id) {
        setSelectedEvent(freshEvent);
      }
    } catch (err) {
      notify(err.message || 'Could not complete registration.', 'error');
      await loadData();
    } finally {
      setRegisteringId(null);
    }
  };

  const scrollToEvents = () => {
    document.getElementById('live-events')?.scrollIntoView({ behavior: 'smooth', block: 'start' });
  };

  return (
    <div className="page-home">
      <section id="discover" className="hero">
        <div className="container hero__grid">
          <div className="hero__content">
            <span className="hero__eyebrow">MongoDB Atlas · Spring Boot JWT · Live Capacity</span>
            <h1 className="hero__title">
              Discover &amp; book live events with <span>zero overbooking</span>.
            </h1>
            <p className="hero__subtitle">
              Browse real-time seat availability, register with instant confirmation, and track your
              status—backed by atomic database capacity enforcement.
            </p>
            <div className="hero__cta">
              <button type="button" className="btn btn--primary btn--lg" onClick={scrollToEvents}>
                Explore Live Events
              </button>
              {isUser && (
                <Link to="/dashboard" className="btn btn--outline-light btn--lg">
                  View My Registrations
                </Link>
              )}
              {isOrganizer && (
                <Link to="/organizer" className="btn btn--outline-light btn--lg">
                  Open Organizer Studio
                </Link>
              )}
              {!isAuthenticated && (
                <Link to="/register" className="btn btn--outline-light btn--lg">
                  Create Account
                </Link>
              )}
            </div>
          </div>

          <div className="hero__stats" aria-label="Live platform statistics">
            <div className="stat-tile">
              <span className="stat-tile__value">{metrics.total}</span>
              <span className="stat-tile__label">Published Events</span>
            </div>
            <div className="stat-tile">
              <span className="stat-tile__value">{metrics.open}</span>
              <span className="stat-tile__label">Open for Booking</span>
            </div>
            <div className="stat-tile">
              <span className="stat-tile__value">{metrics.seatsLeft}</span>
              <span className="stat-tile__label">Available Seats</span>
            </div>
            <div className="stat-tile">
              <span className="stat-tile__value">{metrics.totalBooked}</span>
              <span className="stat-tile__label">Confirmed Bookings</span>
            </div>
          </div>
        </div>
      </section>

      <section id="live-events" className="section">
        <div className="container">
          <div className="section-head">
            <div>
              <h2>Live Event Directory</h2>
              <p>Click any event card to inspect full details, live seat meter, and instant booking.</p>
            </div>
            <button type="button" className="btn btn--ghost btn--sm" onClick={loadData} disabled={loading}>
              {loading ? 'Refreshing...' : '↻ Refresh Live Seats'}
            </button>
          </div>

          <div className="filter-bar">
            <div className="filter-bar__search">
              <label htmlFor="event-search" className="visually-hidden">
                Search events
              </label>
              <input
                id="event-search"
                type="search"
                className="input"
                placeholder="Search by event name, venue, or topic..."
                value={search}
                onChange={(e) => setSearch(e.target.value)}
              />
            </div>

            <div className="filter-bar__pills" role="group" aria-label="Filter by event status">
              {STATUS_FILTERS.map((status) => (
                <button
                  key={status}
                  type="button"
                  className={`pill-btn ${statusFilter === status ? 'pill-btn--active' : ''}`}
                  onClick={() => setStatusFilter(status)}
                >
                  {status}
                </button>
              ))}
            </div>

            <div className="filter-bar__sort">
              <label htmlFor="event-sort" className="visually-hidden">
                Sort events
              </label>
              <select
                id="event-sort"
                className="input select"
                value={sortBy}
                onChange={(e) => setSortBy(e.target.value)}
              >
                <option value="date">Sort: Soonest Date</option>
                <option value="seats">Sort: Most Seats Left</option>
                <option value="filling">Sort: Filling Fast</option>
              </select>
            </div>
          </div>

          {error && (
            <div className="alert alert--error" role="alert">
              <span>{error}</span>
              <button type="button" className="btn btn--ghost btn--sm" onClick={loadData}>
                Retry
              </button>
            </div>
          )}

          {loading ? (
            <div className="events-grid">
              {[1, 2, 3].map((n) => (
                <div key={n} className="skeleton-card" aria-hidden="true" />
              ))}
            </div>
          ) : filteredEvents.length === 0 ? (
            <div className="empty-state">
              <h3>No matching events found</h3>
              <p>Try clearing your search or selecting the ALL status filter.</p>
              <button
                type="button"
                className="btn btn--ghost btn--sm"
                onClick={() => {
                  setSearch('');
                  setStatusFilter('ALL');
                }}
              >
                Reset Filters
              </button>
            </div>
          ) : (
            <div className="events-grid">
              {filteredEvents.map((event) => (
                <EventCard
                  key={event.id}
                  event={event}
                  isUser={isUser}
                  isRegistered={myRegistrationIds.has(event.id)}
                  registering={registeringId === event.id}
                  onSelect={setSelectedEvent}
                  onRegister={handleRegister}
                />
              ))}
            </div>
          )}
        </div>
      </section>

      <section id="how-it-works" className="section section--tinted">
        <div className="container">
          <div className="section-head">
            <div>
              <h2>How Capacity Enforcement Works</h2>
              <p>Built end-to-end for strict role isolation and concurrency-safe seat booking.</p>
            </div>
          </div>

          <div className="flow-grid">
            <div className="flow-card scroll-reveal">
              <span className="flow-card__step">01</span>
              <h3>Role-Based JWT Access</h3>
              <p>
                <strong>USER</strong> accounts browse events, book seats, and view registration status.{' '}
                <strong>ORGANIZER</strong> accounts create events, adjust capacity, and inspect attendee lists.
              </p>
            </div>
            <div className="flow-card scroll-reveal">
              <span className="flow-card__step">02</span>
              <h3>Atomic Seat Reservation</h3>
              <p>
                Every registration runs inside a MongoDB transaction with atomic seat decrements and a
                compound unique index—preventing double-booking and negative seat counts.
              </p>
            </div>
            <div className="flow-card scroll-reveal">
              <span className="flow-card__step">03</span>
              <h3>Automatic FULL Closure</h3>
              <p>
                When the final seat is booked, the backend immediately flips the event status to{' '}
                <code>FULL</code> and rejects any further registration attempts with <code>409 Conflict</code>.
              </p>
            </div>
          </div>
        </div>
      </section>

      <ModalDialog
        open={Boolean(selectedEvent)}
        title={selectedEvent?.eventName || 'Event Details'}
        onClose={() => setSelectedEvent(null)}
      >
        {selectedEvent && (
          <div className="event-detail">
            <div className="event-detail__badges">
              <span className={statusBadgeClass(selectedEvent.status)}>{selectedEvent.status}</span>
              {myRegistrationIds.has(selectedEvent.id) && (
                <span className="badge badge--registered">You are Registered</span>
              )}
            </div>

            <p className="event-detail__desc">{selectedEvent.description}</p>

            <dl className="detail-grid">
              <div>
                <dt>Date</dt>
                <dd>{formatDate(selectedEvent.eventDate)}</dd>
              </div>
              <div>
                <dt>Time</dt>
                <dd>{formatTime(selectedEvent.eventTime)}</dd>
              </div>
              <div>
                <dt>Venue</dt>
                <dd>{selectedEvent.venue}</dd>
              </div>
              <div>
                <dt>Capacity</dt>
                <dd>
                  {selectedEvent.currentRegistrations} / {selectedEvent.maximumCapacity} registered (
                  <strong>{selectedEvent.availableSeats}</strong> left)
                </dd>
              </div>
            </dl>

            <div className="capacity-meter">
              <div className="capacity-meter__track">
                <div
                  className={`capacity-meter__fill ${selectedEvent.status === 'FULL' ? 'capacity-meter__fill--full' : ''}`}
                  style={{ width: `${capacityPercent(selectedEvent)}%` }}
                />
              </div>
            </div>

            <div className="modal-actions">
              {isUser ? (
                <button
                  type="button"
                  className="btn btn--primary"
                  disabled={
                    selectedEvent.status !== 'OPEN' ||
                    selectedEvent.availableSeats <= 0 ||
                    myRegistrationIds.has(selectedEvent.id) ||
                    registeringId === selectedEvent.id
                  }
                  onClick={() => handleRegister(selectedEvent)}
                >
                  {myRegistrationIds.has(selectedEvent.id)
                    ? 'Already Registered (Confirmed)'
                    : registeringId === selectedEvent.id
                      ? 'Confirming Seat...'
                      : selectedEvent.status === 'OPEN' && selectedEvent.availableSeats > 0
                        ? 'Confirm Registration'
                        : `Registration Closed (${selectedEvent.status})`}
                </button>
              ) : isOrganizer ? (
                <Link to="/organizer" className="btn btn--primary" onClick={() => setSelectedEvent(null)}>
                  Manage in Organizer Studio
                </Link>
              ) : (
                <Link to="/login" className="btn btn--primary" onClick={() => setSelectedEvent(null)}>
                  Sign In as USER to Register
                </Link>
              )}
            </div>
          </div>
        )}
      </ModalDialog>
    </div>
  );
}
