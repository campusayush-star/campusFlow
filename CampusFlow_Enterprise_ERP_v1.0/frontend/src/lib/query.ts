"use client";
import { useMutation, useQuery, useQueryClient, type UseQueryOptions } from "@tanstack/react-query";
import { api } from "./api";
import { useToast } from "@/components/toast";

type Params = Record<string, string | number | boolean | null | undefined>;

/** GET with caching; key is derived from path + params. */
export function useGet<T>(path: string | null, params?: Params, opts?: Partial<UseQueryOptions<T>>) {
  return useQuery<T>({
    queryKey: [path, params ?? {}],
    queryFn: () => api.get<T>(path as string, params),
    enabled: !!path && (opts?.enabled ?? true),
    ...opts,
  });
}

/** Mutation that shows a toast and refreshes matching queries. */
export function useAction<V = void, R = unknown>(fn: (v: V) => Promise<R>, opts?: { success?: string | ((r: R) => string); invalidate?: string[]; onDone?: (r: R) => void }) {
  const qc = useQueryClient();
  const toast = useToast();
  return useMutation<R, Error, V>({
    mutationFn: fn,
    onSuccess: (r) => {
      if (opts?.success) toast(typeof opts.success === "function" ? opts.success(r) : opts.success);
      for (const p of opts?.invalidate ?? []) qc.invalidateQueries({ predicate: (q) => String(q.queryKey[0] ?? "").startsWith(p) });
      opts?.onDone?.(r);
    },
    onError: (e) => toast(e.message, "error"),
  });
}
