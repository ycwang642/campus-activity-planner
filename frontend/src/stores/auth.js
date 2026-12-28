import { reactive } from 'vue';
import { authApi } from '../api/endpoints.js';
import { refreshCsrfToken, resetCsrfToken } from '../api/client.js';

export const authStore = reactive({
  user: null,
  initialized: false,
  loading: false,
  dataVersion: 0,
});

let initPromise = null;

export async function initAuth() {
  if (authStore.initialized) {
    return authStore.user;
  }
  if (initPromise) {
    return initPromise;
  }
  initPromise = (async () => {
    authStore.loading = true;
    try {
      const profile = await authApi.getProfile({ skipAuthRedirect: true });
      authStore.user = profile;
      await refreshCsrfToken().catch(() => null);
    } catch {
      authStore.user = null;
    } finally {
      authStore.initialized = true;
      authStore.loading = false;
      initPromise = null;
    }
    return authStore.user;
  })();

  return initPromise;
}

export async function loginAccount({ username, password }) {
  await refreshCsrfToken();
  const profile = await authApi.login({ username, password });
  authStore.user = profile;
  authStore.initialized = true;
  resetCsrfToken();
  await refreshCsrfToken();
  return profile;
}

export async function registerAccount({ username, password, displayName }) {
  await refreshCsrfToken();
  return authApi.register({ username, password, displayName });
}

export async function logoutAccount() {
  try {
    await authApi.logout();
  } finally {
    clearAuthSession();
  }
}

export async function refreshProfile() {
  const profile = await authApi.getProfile();
  authStore.user = profile;
  return profile;
}

export function updateStoredProfile(profile) {
  authStore.user = profile;
}

export function clearAuthSession() {
  authStore.user = null;
  authStore.initialized = true;
  resetCsrfToken();
}

export function bumpDataVersion() {
  authStore.dataVersion += 1;
}
