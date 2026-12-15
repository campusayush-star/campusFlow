import { afterEach, describe, expect, it, vi } from "vitest";
import { ApiError, api, qs, setAccessToken } from "./api";

describe("api client", () => {
  afterEach(() => { vi.unstubAllGlobals(); setAccessToken(null); });

  it("builds query strings without empty values", () => {
    expect(qs({ q: "ravi", page: 0, empty: "", none: undefined })).toBe("?q=ravi&page=0");
    expect(qs()).toBe("");
  });

  it("sends the bearer token and surfaces problem details as ApiError", async () => {
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({ status: 403, detail: "Missing permission payroll.read" }), { status: 403 }));
    vi.stubGlobal("fetch", fetchMock);
    setAccessToken("tok");
    const err = await api.get("/payroll/runs").catch((e) => e);
    expect(err).toBeInstanceOf(ApiError);
    expect((err as ApiError).status).toBe(403);
    expect(fetchMock.mock.calls[0][1].headers.Authorization).toBe("Bearer tok");
  });
});
