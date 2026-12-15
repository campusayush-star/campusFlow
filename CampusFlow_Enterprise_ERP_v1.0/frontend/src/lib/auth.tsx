"use client";
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from "react";
import { api, onSessionExpired, refreshSession, setAccessToken } from "./api";

export type Scope = "ALL" | "CAMPUS" | "DEPARTMENT" | "ASSIGNED" | "OWN" | "CHILDREN";
export type Me = {
  id: string; institutionId: string | null; email: string; fullName: string; roles: string[]; portal: string;
  permissions: Record<string, Scope>; employeeId?: string; studentId?: string; guardianId?: string; campusIds: string[];
  mustChangePassword?: boolean;
};

type LoginResult = { accessToken?: string; user?: Me; mfaRequired?: boolean; challenge?: string; mustChangePassword?: boolean };

type AuthState = {
  me: Me | null;
  ready: boolean;
  can: (perm: string) => boolean;
  scope: (perm: string) => Scope | undefined;
  login: (email: string, password: string) => Promise<LoginResult>;
  verifyMfa: (challenge: string, code: string) => Promise<LoginResult>;
  logout: () => Promise<void>;
  reload: () => Promise<void>;
};

const Ctx = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null);
  const [ready, setReady] = useState(false);

  const reload = useCallback(async () => {
    try { setMe(await api.get<Me>("/auth/me")); } catch { setMe(null); }
  }, []);

  useEffect(() => {
    onSessionExpired(() => { setAccessToken(null); setMe(null); });
    (async () => {
      if (await refreshSession()) await reload();
      setReady(true);
    })();
  }, [reload]);

  const complete = useCallback(async (r: LoginResult) => {
    if (r.accessToken) {
      setAccessToken(r.accessToken);
      await reload();
    }
    return r;
  }, [reload]);

  const value = useMemo<AuthState>(() => ({
    me, ready,
    can: (p) => !!me?.permissions?.[p],
    scope: (p) => me?.permissions?.[p],
    login: async (email, password) => complete(await api.post<LoginResult>("/auth/login", { email, password })),
    verifyMfa: async (challenge, code) => complete(await api.post<LoginResult>("/auth/mfa/verify", { challenge, code })),
    logout: async () => {
      try { await api.post("/auth/logout"); } finally { setAccessToken(null); setMe(null); }
    },
    reload,
  }), [me, ready, complete, reload]);

  return <Ctx.Provider value={value}>{children}</Ctx.Provider>;
}

export function useAuth() {
  const c = useContext(Ctx);
  if (!c) throw new Error("useAuth outside AuthProvider");
  return c;
}

/** Landing page for a portal after sign-in. */
export function homeFor(me: Me): string {
  if (me.portal === "PLATFORM") return "/platform";
  if (me.portal === "STUDENT" || me.portal === "PARENT") return "/family";
  if (me.permissions["dashboard.admin"]) return "/dashboard";
  if (me.portal === "TEACHER") return "/teacher";
  if (me.portal === "FINANCE") return "/fees";
  if (me.portal === "HR") return "/hr";
  if (me.permissions["library.manage"]) return "/operations?tab=library";
  if (me.permissions["transport.manage"]) return "/operations?tab=transport";
  if (me.permissions["hostel.manage"]) return "/operations?tab=hostel";
  if (me.permissions["exam.manage"]) return "/exams";
  if (me.permissions["admission.manage"]) return "/admissions";
  return "/me";
}
