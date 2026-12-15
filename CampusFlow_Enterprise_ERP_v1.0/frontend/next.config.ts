import type { NextConfig } from "next";

/**
 * API calls go to /api/* on the same origin and are forwarded to the Spring
 * Boot backend by src/app/api/[...path]/route.ts (BACKEND_URL is read at
 * runtime, so one image works in every environment). Same-origin keeps the
 * httpOnly refresh cookie first-party.
 */
const securityHeaders = [
  { key: "X-Content-Type-Options", value: "nosniff" },
  { key: "X-Frame-Options", value: "DENY" },
  { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
  { key: "Permissions-Policy", value: "camera=(self), geolocation=(self), microphone=()" },
];

const nextConfig: NextConfig = {
  output: "standalone",
  poweredByHeader: false,
  reactStrictMode: true,
  async headers() {
    return [{ source: "/:path*", headers: securityHeaders }];
  },
};

export default nextConfig;
