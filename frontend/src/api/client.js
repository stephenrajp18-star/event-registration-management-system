const RAW_BASE_URL =
  import.meta.env.VITE_API_BASE_URL ||
  'https://event-registration-management-system-314t.onrender.com';

export const API_BASE_URL = RAW_BASE_URL.replace(/\/+$/, '');
const AUTH_STORAGE_KEY = 'erms_auth_session';

export class ApiError extends Error {
  constructor(message, status, validationErrors = null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.validationErrors = validationErrors;
  }
}

export function getStoredSession() {
  try {
    const raw = localStorage.getItem(AUTH_STORAGE_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    if (!parsed?.token || !parsed?.user) return null;
    return parsed;
  } catch {
    return null;
  }
}

export function saveStoredSession(token, user) {
  localStorage.setItem(AUTH_STORAGE_KEY, JSON.stringify({ token, user }));
}

export function clearStoredSession() {
  localStorage.removeItem(AUTH_STORAGE_KEY);
}

let onUnauthorizedCallback = null;
export function setUnauthorizedHandler(fn) {
  onUnauthorizedCallback = fn;
}

async function request(path, options = {}) {
  const { method = 'GET', body, headers = {}, auth = true } = options;
  const session = getStoredSession();

  const finalHeaders = {
    Accept: 'application/json',
    ...headers,
  };

  if (body !== undefined) {
    finalHeaders['Content-Type'] = 'application/json';
  }

  if (auth && session?.token) {
    finalHeaders.Authorization = `Bearer ${session.token}`;
  }

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method,
      headers: finalHeaders,
      body: body !== undefined ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(
      'Unable to reach the backend server. If Render is waking up from sleep, please wait a few seconds and retry.',
      0
    );
  }

  if (response.status === 204) {
    return null;
  }

  let data = null;
  const contentType = response.headers.get('content-type') || '';
  if (contentType.includes('application/json')) {
    try {
      data = await response.json();
    } catch {
      data = null;
    }
  }

  if (!response.ok) {
    if (response.status === 401 && auth && session?.token && onUnauthorizedCallback) {
      onUnauthorizedCallback();
    }

    const validationDetails = data?.validationErrors
      ? Object.values(data.validationErrors).join(' · ')
      : null;

    const message =
      validationDetails ||
      data?.message ||
      `Request failed with status ${response.status}`;

    throw new ApiError(message, response.status, data?.validationErrors || null);
  }

  return data;
}

export const authApi = {
  register: (payload, organizerSecret) =>
    request('/api/auth/register', {
      method: 'POST',
      body: payload,
      auth: false,
      headers: organizerSecret ? { 'X-Organizer-Secret': organizerSecret } : {},
    }),

  login: (payload) =>
    request('/api/auth/login', {
      method: 'POST',
      body: payload,
      auth: false,
    }),
};

export const eventsApi = {
  list: (status) => {
    const query = status && status !== 'ALL' ? `?status=${encodeURIComponent(status)}` : '';
    return request(`/api/events${query}`, { auth: false });
  },

  getById: (id) => request(`/api/events/${encodeURIComponent(id)}`, { auth: false }),

  create: (payload) =>
    request('/api/events', {
      method: 'POST',
      body: payload,
    }),

  update: (id, payload) =>
    request(`/api/events/${encodeURIComponent(id)}`, {
      method: 'PUT',
      body: payload,
    }),

  remove: (id) =>
    request(`/api/events/${encodeURIComponent(id)}`, {
      method: 'DELETE',
    }),
};

export const registrationsApi = {
  registerForEvent: (eventId) =>
    request(`/api/registrations/${encodeURIComponent(eventId)}`, {
      method: 'POST',
    }),

  myRegistrations: () => request('/api/registrations/my'),

  eventRegistrations: (eventId) =>
    request(`/api/registrations/event/${encodeURIComponent(eventId)}`),
};

export const organizerApi = {
  events: () => request('/api/organizer/events'),

  dashboard: () => request('/api/organizer/dashboard'),

  eventRegistrations: (eventId) =>
    request(`/api/organizer/events/${encodeURIComponent(eventId)}/registrations`),
};
