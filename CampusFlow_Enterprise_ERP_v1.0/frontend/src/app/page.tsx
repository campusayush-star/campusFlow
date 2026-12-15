"use client";
import { useEffect } from "react";
import { useRouter } from "next/navigation";
import { homeFor, useAuth } from "@/lib/auth";
import { Loading } from "@/components/ui";

export default function Root() {
  const { me, ready } = useAuth();
  const router = useRouter();
  useEffect(() => {
    if (!ready) return;
    router.replace(me ? homeFor(me) : "/login");
  }, [me, ready, router]);
  return <div style={{ padding: 40 }}><Loading /></div>;
}
