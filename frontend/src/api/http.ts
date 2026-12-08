import axios, { type InternalAxiosRequestConfig } from "axios";
import { z } from "zod";
import { env } from "@/lib/env";
import { ApiError } from "./error";
import {
  expireSession,
  getAccessToken,
  getRefreshToken,
  getSessionId,
  getSessionVersion,
  replaceTokens,
} from "./session";

export { ApiError } from "./error";

declare module "axios" {
  interface AxiosRequestConfig {
    authMode?: "none" | "session";
    sessionVersion?: number;
    sessionId?: string | null;
    sentToken?: string | null;
    retried?: boolean;
  }
}

const defaults = { baseURL: env.apiBaseUrl || undefined, timeout: 15000 };
export const http = axios.create(defaults);
const refreshHttp = axios.create(defaults);
const REFRESH_LOCK_TIMEOUT_MS = 8_000;
const tokensSchema = z.object({ accessToken: z.string().min(1), refreshToken: z.string().min(1) });
let pending: { version: number; sessionId: string | null; promise: Promise<string> } | undefined;

function sessionChanged(version: number, sessionId: string | null) {
  return version !== getSessionVersion() || sessionId !== getSessionId();
}

function changedSessionError() {
  return new ApiError("Phiên đăng nhập đã thay đổi. Vui lòng thử lại.", 401);
}

function normalizeError(error: unknown): Error {
  if (!axios.isAxiosError(error)) return error instanceof Error ? error : new ApiError("Yêu cầu không thành công.");
  const status = error.response?.status;
  const body = error.response?.data;
  const errorCode =
    typeof body?.errorCode === "string" ? body.errorCode : typeof body?.code === "string" ? body.code : undefined;
  if (status !== undefined && status >= 500 && errorCode !== "PAYMENT_NOT_CONFIGURED") {
    return new ApiError("Máy chủ chưa xử lý được yêu cầu. Vui lòng thử lại.", status, undefined, errorCode);
  }
  const responseMessage = typeof body?.message === "string" ? body.message : body?.detail;
  const validation = body?.errors;
  const messages: unknown[] = Array.isArray(validation)
    ? validation
    : validation && typeof validation === "object"
      ? Object.values(validation).flat()
      : [];
  const joinedValidation = messages.filter((item): item is string => typeof item === "string").join(" ");
  const message =
    joinedValidation ||
    (typeof responseMessage === "string"
      ? responseMessage
      : status === 401
        ? "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại."
        : status === 403
          ? "Bạn không có quyền thực hiện thao tác này."
          : error.code === "ECONNABORTED"
            ? "Máy chủ phản hồi quá chậm. Vui lòng thử lại."
            : !error.response
              ? "Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối và thử lại."
              : `Yêu cầu thất bại (HTTP ${status})`);
  return new ApiError(message, status, /^([A-Za-z]+):/.exec(message)?.[1], errorCode, validation);
}

function refreshSession(version: number, sessionId: string | null, sentToken: string | null): Promise<string> {
  if (pending?.version === version && pending.sessionId === sessionId) return pending.promise;

  const refresh = async () => {
    if (sessionChanged(version, sessionId)) throw changedSessionError();
    const currentToken = getAccessToken();
    if (currentToken && currentToken !== sentToken) return currentToken;
    const refreshToken = getRefreshToken();
    if (!refreshToken) {
      expireSession(version);
      throw new ApiError("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", 401);
    }
    try {
      const response = await refreshHttp.post(
        "/auth/refresh-token",
        { refreshToken },
        { baseURL: http.defaults.baseURL }
      );
      if (sessionChanged(version, sessionId)) throw changedSessionError();
      const parsed = tokensSchema.safeParse(response.data?.data);
      if (response.data?.success !== true || !parsed.success) {
        expireSession(version);
        throw new ApiError("Phản hồi làm mới phiên không hợp lệ.", 401);
      }
      replaceTokens(parsed.data.accessToken, parsed.data.refreshToken);
      return parsed.data.accessToken;
    } catch (error) {
      if (sessionChanged(version, sessionId)) throw changedSessionError();
      if (axios.isAxiosError(error) && [400, 401, 403].includes(error.response?.status ?? 0)) expireSession(version);
      throw normalizeError(error);
    }
  };

  // Refresh tokens rotate. Remembered tabs coordinate before reading the current token.
  const acquireDeadline = AbortSignal.timeout(REFRESH_LOCK_TIMEOUT_MS);
  const promise =
    sessionId && navigator.locks
      ? navigator.locks
          .request(`futa-refresh:${sessionId}`, { signal: acquireDeadline }, refresh)
          .catch((error: unknown) => {
            if (error === acquireDeadline.reason) {
              throw new ApiError("Đang chờ gia hạn phiên ở thẻ khác. Vui lòng thử lại.");
            }
            throw error;
          })
      : refresh();
  pending = { version, sessionId, promise };
  const clearPending = () => {
    if (pending?.promise === promise) pending = undefined;
  };
  void promise.then(clearPending, clearPending);
  return promise;
}

function waitForRefresh(promise: Promise<string>, signal?: InternalAxiosRequestConfig["signal"]) {
  if (!signal?.addEventListener) return promise;
  let abort: () => void;
  return new Promise<string>((resolve, reject) => {
    abort = () => reject(new axios.CanceledError());
    signal.addEventListener?.("abort", abort, { once: true });
    if (signal.aborted) abort();
    // Other requests can still use the same refresh after this caller stops waiting.
    void promise.then(resolve, reject);
  }).finally(() => signal.removeEventListener?.("abort", abort));
}

http.interceptors.request.use((config) => {
  if (config.authMode === "none") return config;
  config.sessionVersion ??= getSessionVersion();
  config.sessionId ??= getSessionId();
  if (sessionChanged(config.sessionVersion, config.sessionId)) throw changedSessionError();
  config.sentToken = getAccessToken();
  if (config.sentToken) config.headers.set("Authorization", `Bearer ${config.sentToken}`);
  return config;
});

async function retryAuthenticated(config: InternalAxiosRequestConfig) {
  const version = config.sessionVersion ?? getSessionVersion();
  const sessionId = config.sessionId ?? null;
  if (sessionChanged(version, sessionId)) throw changedSessionError();
  if (config.retried) {
    expireSession(version);
    throw new ApiError("Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.", 401);
  }
  if (config.signal?.aborted) throw new axios.CanceledError();
  await waitForRefresh(refreshSession(version, sessionId, config.sentToken ?? null), config.signal);
  if (sessionChanged(version, sessionId)) throw changedSessionError();
  return http.request({ ...config, retried: true });
}

http.interceptors.response.use(
  (response) => {
    if (
      response.config.sessionVersion !== undefined &&
      sessionChanged(response.config.sessionVersion, response.config.sessionId ?? null)
    ) {
      throw changedSessionError();
    }
    if (
      response.status !== 204 &&
      (!response.data || typeof response.data !== "object" || typeof response.data.success !== "boolean")
    ) {
      throw new ApiError("Máy chủ trả về dữ liệu không hợp lệ. Vui lòng kiểm tra cấu hình API.", response.status);
    }
    if (response.data?.success === false)
      throw new ApiError(response.data.message || "Yêu cầu không thành công.", response.status);
    return response;
  },
  async (error: unknown) => {
    if (axios.isCancel(error)) throw error;
    if (
      axios.isAxiosError(error) &&
      error.response?.status === 401 &&
      error.config?.authMode !== "none" &&
      error.config
    )
      return retryAuthenticated(error.config);
    throw normalizeError(error);
  }
);
