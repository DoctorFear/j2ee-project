import { useEffect, type ReactNode } from "react";
import { useAuthStore } from "@/features/auth";
import { AUTH_EXPIRED_EVENT, subscribeToSessionChanges } from "@/api/session";
import { SessionErrorPage } from "../pages/SessionErrorPage";

export function AuthSession({ children }: { children: ReactNode }) {
  const error = useAuthStore((state) => state.bootstrapError);
  const loading = useAuthStore((state) => state.loading);

  useEffect(() => {
    const { initializeAuth, clearSession, synchronizeSession } = useAuthStore.getState();

    window.addEventListener(AUTH_EXPIRED_EVENT, synchronizeSession);
    const unsubscribeStorage = subscribeToSessionChanges(synchronizeSession, clearSession);
    void initializeAuth();

    return () => {
      window.removeEventListener(AUTH_EXPIRED_EVENT, synchronizeSession);
      unsubscribeStorage();
    };
  }, []);

  if (error)
    return (
      <SessionErrorPage error={error} loading={loading} onRetry={() => void useAuthStore.getState().initializeAuth()} />
    );

  return children;
}
