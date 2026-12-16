export function formatDate(dateStr) {
  if (!dateStr) return 'TBD';
  const parts = String(dateStr).split('-');
  if (parts.length !== 3) return dateStr;
  const date = new Date(Number(parts[0]), Number(parts[1]) - 1, Number(parts[2]));
  if (Number.isNaN(date.getTime())) return dateStr;
  return date.toLocaleDateString(undefined, {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  });
}

export function formatTime(timeStr) {
  if (!timeStr) return 'TBD';
  const [hStr, mStr = '00'] = String(timeStr).split(':');
  const h = Number(hStr);
  const m = Number(mStr);
  if (Number.isNaN(h) || Number.isNaN(m)) return timeStr;
  const period = h >= 12 ? 'PM' : 'AM';
  const hour12 = h % 12 === 0 ? 12 : h % 12;
  return `${hour12}:${String(m).padStart(2, '0')} ${period}`;
}

export function formatInstant(isoStr) {
  if (!isoStr) return '—';
  const d = new Date(isoStr);
  if (Number.isNaN(d.getTime())) return isoStr;
  return d.toLocaleString(undefined, {
    month: 'short',
    day: 'numeric',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
  });
}

export function capacityPercent(event) {
  if (!event?.maximumCapacity) return 0;
  return Math.min(100, Math.round((event.currentRegistrations / event.maximumCapacity) * 100));
}

export function statusBadgeClass(status) {
  switch (status) {
    case 'OPEN':
    case 'CONFIRMED':
      return 'badge badge--open';
    case 'FULL':
      return 'badge badge--full';
    case 'CANCELLED':
      return 'badge badge--cancelled';
    case 'COMPLETED':
      return 'badge badge--completed';
    case 'UPCOMING':
      return 'badge badge--upcoming';
    default:
      return 'badge';
  }
}
