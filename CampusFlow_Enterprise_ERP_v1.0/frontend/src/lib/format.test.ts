import { describe, expect, it } from "vitest";
import { humanize, initials, money, moneyShort, pct, toneOf } from "./format";

describe("format", () => {
  it("formats rupees in Indian grouping", () => {
    expect(money(1234567)).toBe("₹12,34,567");
    expect(money("250.5", true)).toBe("₹250.50");
    expect(money("not a number")).toBe("—");
  });
  it("compacts large amounts into lakh and crore", () => {
    expect(moneyShort(18_40_000)).toBe("₹18.4L");
    expect(moneyShort(2_10_00_000)).toBe("₹2.10Cr");
    expect(moneyShort(4500)).toBe("₹4.5k");
  });
  it("percentages, labels, initials and tones", () => {
    expect(pct(87.456)).toBe("87.5%");
    expect(pct(null)).toBe("—");
    expect(humanize("UNDER_APPROVAL")).toBe("Under approval");
    expect(initials("Alok Srivastava")).toBe("AS");
    expect(toneOf("ABSENT")).toBe("red");
    expect(toneOf("SOMETHING_NEW")).toBe("grey");
  });
});
