import { apiRequest } from './client.js';

export const authApi = {
  getCsrf: () => apiRequest('/api/auth/csrf', { skipAuthRedirect: true }),
  register: ({ username, password, displayName }) =>
    apiRequest('/api/auth/register', {
      method: 'POST',
      body: { username, password, displayName },
      skipAuthRedirect: true,
    }),
  login: ({ username, password }) =>
    apiRequest('/api/auth/login', {
      method: 'POST',
      body: { username, password },
      skipAuthRedirect: true,
    }),
  logout: () =>
    apiRequest('/api/auth/logout', {
      method: 'POST',
      skipAuthRedirect: true,
    }),
  getProfile: (options = {}) =>
    apiRequest('/api/me/profile', {
      skipAuthRedirect: Boolean(options.skipAuthRedirect),
    }),
  updateProfile: ({ displayName, bio }) =>
    apiRequest('/api/me/profile', {
      method: 'PUT',
      body: {
        displayName,
        bio: bio === undefined || bio === null || String(bio).trim() === '' ? null : String(bio).trim(),
      },
    }),
};

export const activityApi = {
  list: ({ keyword, category, college, status, sort, fitSchedule } = {}) =>
    apiRequest('/api/activities', {
      query: {
        keyword,
        category,
        college,
        status,
        sort,
        fitSchedule: fitSchedule ? 'true' : undefined,
      },
    }),
  detail: (activityId) => apiRequest(`/api/activities/${activityId}`),
  recordRecentView: (activityId) =>
    apiRequest(`/api/me/recent-activities/${activityId}`, {
      method: 'POST',
    }),
  listRecent: () => apiRequest('/api/me/recent-activities'),
  favorite: (activityId) =>
    apiRequest(`/api/me/favorite-activities/${activityId}`, {
      method: 'PUT',
    }),
  unfavorite: (activityId) =>
    apiRequest(`/api/me/favorite-activities/${activityId}`, {
      method: 'DELETE',
    }),
  listFavorites: () => apiRequest('/api/me/favorite-activities'),
  getConflicts: (activityId) => apiRequest(`/api/activities/${activityId}/conflicts`),
  register: (activityId, allowConflict = false) =>
    apiRequest(`/api/me/activities/${activityId}`, {
      method: 'PUT',
      query: allowConflict ? { allowConflict: 'true' } : undefined,
    }),
  cancelRegistration: (activityId) =>
    apiRequest(`/api/me/activities/${activityId}`, {
      method: 'DELETE',
    }),
  listMyActivities: ({ status, from, to } = {}) =>
    apiRequest('/api/me/activities', {
      query: { status, from, to },
    }),
  getReminders: () => apiRequest('/api/me/activity-reminders'),
};

export const adminApi = {
  listActivities: ({ keyword, college, category, startFrom, startTo, publicationStatus } = {}) =>
    apiRequest('/api/admin/activities', {
      query: { keyword, college, category, startFrom, startTo, publicationStatus },
    }),
  createActivity: (payload) =>
    apiRequest('/api/admin/activities', {
      method: 'POST',
      body: pickAdminActivityFields(payload),
    }),
  updateActivity: (activityId, payload) =>
    apiRequest(`/api/admin/activities/${activityId}`, {
      method: 'PUT',
      body: pickAdminActivityFields(payload),
    }),
  updatePublicationStatus: (activityId, publicationStatus) =>
    apiRequest(`/api/admin/activities/${activityId}/publication-status`, {
      method: 'PUT',
      body: { publicationStatus },
    }),
  listRegistrations: (activityId) => apiRequest(`/api/admin/activities/${activityId}/registrations`),
  getStatistics: () => apiRequest('/api/admin/statistics'),
};

function pickAdminActivityFields(payload) {
  return {
    title: payload.title,
    college: payload.college,
    category: payload.category,
    imageUrl: payload.imageUrl,
    startAt: payload.startAt,
    endAt: payload.endAt,
    location: payload.location,
    description: payload.description,
    organizer: payload.organizer,
    registrationDeadline: payload.registrationDeadline ?? null,
    capacity: payload.capacity === '' || payload.capacity === undefined ? null : payload.capacity,
  };
}
