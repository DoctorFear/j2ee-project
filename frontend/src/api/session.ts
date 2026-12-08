const ACCESS_KEY = "futa_access_token";
const REFRESH_KEY = "futa_refresh_token";
const SESSION_KEY = "futa_session_id";
const LOGOUT_KEY = "futa_logged_out_session";
export const AUTH_EXPIRED_EVENT = "futa-auth-expired";
let version = 0;

function getTokenStorage(): Storage {
  return typeof sessionStorage !== "undefined" && sessionStorage.getItem(ACCESS_KEY) ? sessionStorage : localStorage;
}

export const getSessionVersion = () => version;
export const getSessionId = () => getTokenStorage().getItem(SESSION_KEY);
export const getAccessToken = () => getTokenStorage().getItem(ACCESS_KEY);
export const getRefreshToken = () => getTokenStorage().getItem(REFRESH_KEY);

export function setTokens(accessToken: string, refreshToken: string, rememberMe = true): void {
  version += 1;
  const storage = rememberMe ? localStorage : sessionStorage;
  const previous = rememberMe ? sessionStorage : localStorage;
  previous.removeItem(ACCESS_KEY);
  previous.removeItem(REFRESH_KEY);
  previous.removeItem(SESSION_KEY);
  storage.setItem(ACCESS_KEY, accessToken);
  storage.setItem(REFRESH_KEY, refreshToken);
  storage.setItem(SESSION_KEY, crypto.randomUUID());
}

export function replaceTokens(accessToken: string, refreshToken: string): void {
  const storage = getTokenStorage();
  storage.setItem(ACCESS_KEY, accessToken);
  storage.setItem(REFRESH_KEY, refreshToken);
}

export function clearTokens(): void {
  version += 1;
  const storage = getTokenStorage();
  const sessionId = storage.getItem(SESSION_KEY);
  storage.removeItem(ACCESS_KEY);
  storage.removeItem(REFRESH_KEY);
  storage.removeItem(SESSION_KEY);
  if (sessionId) localStorage.setItem(LOGOUT_KEY, sessionId);
}

export function subscribeToSessionChanges(onChange: () => void, onClear: () => void): () => void {
  const handleStorage = (event: StorageEvent) => {
    if (event.storageArea !== localStorage) return;
    if (getTokenStorage() === sessionStorage) {
      if (event.key === LOGOUT_KEY && event.newValue && event.newValue === getSessionId()) onClear();
      return;
    }
    if (
      event.key === SESSION_KEY ||
      event.key === null ||
      (event.key === ACCESS_KEY && event.newValue === null && !getAccessToken())
    ) {
      version += 1;
      onChange();
    }
  };
  window.addEventListener("storage", handleStorage);
  return () => window.removeEventListener("storage", handleStorage);
}

export function expireSession(expectedVersion: number): void {
  if (expectedVersion !== version) return;
  clearTokens();
  window.dispatchEvent(new Event(AUTH_EXPIRED_EVENT));
}
