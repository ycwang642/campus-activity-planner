export class ApiError extends Error {
  constructor({ status, code, message, fieldErrors = [], details = null }) {
    super(message || '请求失败');
    this.name = 'ApiError';
    this.status = status;
    this.code = code || 'INTERNAL_ERROR';
    this.fieldErrors = Array.isArray(fieldErrors) ? fieldErrors : [];
    this.details = details ?? null;
  }
}

const WRITE_METHODS = new Set(['POST', 'PUT', 'DELETE']);

let csrfToken = null;
let csrfPromise = null;
let authRequiredHandler = null;

export function setAuthRequiredHandler(handler) {
  authRequiredHandler = handler;
}

export function resetCsrfToken() {
  csrfToken = null;
  csrfPromise = null;
}

export async function refreshCsrfToken() {
  if (csrfPromise) {
    return csrfPromise;
  }
  csrfPromise = (async () => {
    const response = await fetch('/api/auth/csrf', {
      method: 'GET',
      credentials: 'same-origin',
    });
    const data = await parseJsonSafe(response);
    if (!response.ok) {
      throw toApiError(response.status, data);
    }
    csrfToken = data?.token || null;
    return csrfToken;
  })();

  try {
    return await csrfPromise;
  } finally {
    csrfPromise = null;
  }
}

async function ensureCsrfToken() {
  if (csrfToken) {
    return csrfToken;
  }
  return refreshCsrfToken();
}

async function parseJsonSafe(response) {
  if (response.status === 204) {
    return null;
  }
  const text = await response.text();
  if (!text) {
    return null;
  }
  try {
    return JSON.parse(text);
  } catch {
    return null;
  }
}

function toApiError(status, payload) {
  if (payload && typeof payload === 'object' && payload.code) {
    return new ApiError({
      status,
      code: payload.code,
      message: payload.message,
      fieldErrors: payload.fieldErrors,
      details: payload.details,
    });
  }
  return new ApiError({
    status,
    code: status === 401 ? 'AUTH_REQUIRED' : 'INTERNAL_ERROR',
    message: status >= 500 ? '服务器开小差了，请稍后重试并核对结果。' : '请求未能完成，请重试。',
  });
}

function buildUrl(path, query) {
  if (!query) return path;
  const params = new URLSearchParams();
  for (const [key, value] of Object.entries(query)) {
    if (value === undefined || value === null || value === '') {
      continue;
    }
    params.append(key, String(value));
  }
  const qs = params.toString();
  return qs ? `${path}?${qs}` : path;
}

export async function apiRequest(
  path,
  { method = 'GET', query, body, skipAuthRedirect = false, _retriedCsrf = false } = {}
) {
  const upperMethod = method.toUpperCase();
  const headers = {};

  if (WRITE_METHODS.has(upperMethod)) {
    const token = await ensureCsrfToken();
    if (token) {
      headers['X-CSRF-TOKEN'] = token;
    }
  }

  let serializedBody;
  if (body !== undefined) {
    headers['Content-Type'] = 'application/json; charset=utf-8';
    serializedBody = JSON.stringify(body);
  }

  let response;
  try {
    response = await fetch(buildUrl(path, query), {
      method: upperMethod,
      credentials: 'same-origin',
      headers,
      body: serializedBody,
    });
  } catch {
    throw new ApiError({
      status: 0,
      code: 'NETWORK_ERROR',
      message: '网络连接异常，请检查网络或后端服务后重试。',
    });
  }

  const data = await parseJsonSafe(response);

  if (response.ok) {
    return data;
  }

  const err = toApiError(response.status, data);

  if (err.status === 403 && err.code === 'CSRF_FAILED' && !_retriedCsrf) {
    resetCsrfToken();
    await refreshCsrfToken();
    return apiRequest(path, {
      method: upperMethod,
      query,
      body,
      skipAuthRedirect,
      _retriedCsrf: true,
    });
  }

  if (err.status === 401 && err.code === 'AUTH_REQUIRED' && !skipAuthRedirect && authRequiredHandler) {
    authRequiredHandler();
  }

  throw err;
}
