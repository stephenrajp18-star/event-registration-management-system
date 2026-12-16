import { capacityPercent, formatDate, formatTime, statusBadgeClass } from '../utils/formatters';

export function EventCard({ event, isRegistered, isUser, onSelect, onRegister, registering }) {
  const fillPct = capacityPercent(event);
  const isOpen = event.status === 'OPEN' && event.availableSeats > 0;

  return (
    <article className="event-card scroll-reveal">
      <div className="event-card__top">
        <span className={statusBadgeClass(event.status)}>{event.status}</span>
        {isRegistered && <span className="badge badge--registered">Registered</span>}
      </div>

      <h3 className="event-card__title">{event.eventName}</h3>
      <p className="event-card__desc">{event.description}</p>

      <dl className="event-card__meta">
        <div>
          <dt>Date</dt>
          <dd>{formatDate(event.eventDate)}</dd>
        </div>
        <div>
          <dt>Time</dt>
          <dd>{formatTime(event.eventTime)}</dd>
        </div>
        <div className="event-card__venue">
          <dt>Venue</dt>
          <dd>{event.venue}</dd>
        </div>
      </dl>

      <div className="capacity-meter">
        <div className="capacity-meter__labels">
          <span>
            <strong>{event.availableSeats}</strong> seats left
          </span>
          <span>
            {event.currentRegistrations} / {event.maximumCapacity} filled ({fillPct}%)
          </span>
        </div>
        <div className="capacity-meter__track" role="progressbar" aria-valuenow={fillPct} aria-valuemin={0} aria-valuemax={100}>
          <div
            className={`capacity-meter__fill ${event.status === 'FULL' ? 'capacity-meter__fill--full' : ''}`}
            style={{ width: `${fillPct}%` }}
          />
        </div>
      </div>

      <div className="event-card__actions">
        <button type="button" className="btn btn--ghost btn--sm" onClick={() => onSelect(event)}>
          View Details
        </button>
        {isUser && (
          <button
            type="button"
            className="btn btn--primary btn--sm"
            disabled={!isOpen || isRegistered || registering}
            onClick={() => onRegister(event)}
          >
            {isRegistered
              ? 'Registered'
              : registering
                ? 'Booking...'
                : isOpen
                  ? 'Register'
                  : event.status === 'FULL'
                    ? 'Event Full'
                    : event.status}
          </button>
        )}
      </div>
    </article>
  );
}
