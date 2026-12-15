"use client";
import { QueryCache, QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { useEffect, useState, type ReactNode } from "react";
import { AuthProvider } from "@/lib/auth";
import { ToastProvider, useToast } from "@/components/toast";
import { ApiError } from "@/lib/api";

export function Providers({ children }: { children: ReactNode }) {
  const [cache] = useState(() => new QueryCache());
  const [client] = useState(() => new QueryClient({
    queryCache: cache,
    defaultOptions: {
      queries: {
        staleTime: 20_000,
        refetchOnWindowFocus: false,
        retry: (n, e) => !(e instanceof ApiError && e.status >= 400 && e.status < 500) && n < 2,
      },
    },
  }));
  return (
    <QueryClientProvider client={client}>
      <ToastProvider><QueryErrors cache={cache} /><AuthProvider>{children}</AuthProvider></ToastProvider>
    </QueryClientProvider>
  );
}

/** Surfaces failed background loads (403, 500, network) so a page never sits on a skeleton silently. */
function QueryErrors({ cache }: { cache: QueryCache }) {
  const toast = useToast();
  useEffect(() => cache.subscribe((e) => {
    if (e.type !== "updated" || e.action.type !== "error") return;
    const err = e.action.error as ApiError;
    if (err instanceof ApiError && (err.status === 401 || err.status === 400)) return;
    toast(err instanceof ApiError && err.status === 403 ? `Access refused: ${err.message}` : err.message || "Could not load data", "error");
  }), [cache, toast]);
  return null;
}
