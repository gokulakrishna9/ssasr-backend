import { describe, it, expect, afterEach, vi } from "vitest";
import { render, screen, cleanup, waitFor, within, fireEvent } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { MemoryRouter, Route, Routes, useLocation } from "react-router-dom";
import SiteHeader from "./SiteHeader";
import type { NavItem } from "../data/types";
import { HEADER_COLLAPSE_QUERY, theme } from "../theme/theme";

const items: NavItem[] = [
  { label: "Home", path: "/" },
  { label: "About", path: "/about" },
  { label: "Current Research", path: "/current-research" },
  { label: "Research Areas", path: "/current-research" },
];

const nested: NavItem[] = [
  { label: "Home", path: "/" },
  {
    label: "Research",
    path: "/research",
    subItems: [
      { label: "Plants", path: "/research/plants" },
      { label: "Humans", path: "/research/humans" },
    ],
  },
];

function mockViewport(mobile: boolean) {
  window.matchMedia = vi.fn().mockImplementation((query: string) => ({
    matches: mobile,
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn(),
  })) as unknown as typeof window.matchMedia;
}

function Location() {
  return <div data-testid="loc">{useLocation().pathname}</div>;
}

function setup(currentPath = "/") {
  return render(
    <MemoryRouter initialEntries={["/"]}>
      <Routes>
        <Route
          path="*"
          element={
            <>
              <SiteHeader navItems={items} currentPath={currentPath} title="SSASR" />
              <Location />
            </>
          }
        />
      </Routes>
    </MemoryRouter>,
  );
}

afterEach(() => {
  cleanup();
  vi.restoreAllMocks();
});

describe("SiteHeader desktop", () => {
  it("shows a horizontal menu of links and no menu button", () => {
    mockViewport(false);
    setup();
    expect(screen.queryByRole("button", { name: /open navigation menu/i })).toBeNull();
    const nav = screen.getByRole("navigation", { name: /main navigation/i });
    const links = within(nav).getAllByRole("link");
    expect(links.map((l) => l.textContent)).toEqual(items.map((i) => i.label));
    expect(links[1].getAttribute("href")).toBe("/about");
  });

  it("does not warn about duplicate keys for shared paths", () => {
    mockViewport(false);
    const err = vi.spyOn(console, "error").mockImplementation(() => {});
    setup();
    const dup = err.mock.calls.some((c) => String(c[0]).includes("same key"));
    expect(dup).toBe(false);
  });

  it("supports keyboard operation with Tab and Enter", async () => {
    mockViewport(false);
    const user = userEvent.setup();
    setup();
    await user.tab();
    expect(screen.getByRole("link", { name: "SSASR" })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole("link", { name: "Home" })).toHaveFocus();
    await user.tab();
    expect(screen.getByRole("link", { name: "About" })).toHaveFocus();
    await user.keyboard("{Enter}");
    expect(screen.getByTestId("loc").textContent).toBe("/about");
  });
});

describe("SiteHeader mobile", () => {
  it("shows a menu button and hides the links until opened", () => {
    mockViewport(true);
    setup();
    expect(screen.getByRole("button", { name: /open navigation menu/i })).toBeInTheDocument();
    expect(screen.queryByRole("link", { name: "About" })).toBeNull();
  });

  it("opens a drawer listing all items, navigates and closes on selection", async () => {
    mockViewport(true);
    const user = userEvent.setup();
    setup();
    await user.click(screen.getByRole("button", { name: /open navigation menu/i }));
    const nav = await screen.findByRole("navigation", { name: /main navigation/i });
    expect(within(nav).getAllByRole("link").map((l) => l.textContent)).toEqual(items.map((i) => i.label));

    await user.click(within(nav).getByRole("link", { name: "About" }));
    expect(screen.getByTestId("loc").textContent).toBe("/about");
    await waitFor(() => expect(screen.queryByRole("link", { name: "About" })).toBeNull());
  });

  it("opens the drawer with Enter and activates an item with keyboard", async () => {
    mockViewport(true);
    const user = userEvent.setup();
    setup();
    await user.tab();
    expect(screen.getByRole("link", { name: "SSASR" })).toHaveFocus();
    await user.tab();
    const button = screen.getByRole("button", { name: /open navigation menu/i });
    expect(button).toHaveFocus();
    await user.keyboard("{Enter}");
    const nav = await screen.findByRole("navigation", { name: /main navigation/i });
    const link = within(nav).getByRole("link", { name: "About" });
    link.focus();
    await user.keyboard("{Enter}");
    expect(screen.getByTestId("loc").textContent).toBe("/about");
  });

  it("closes the drawer on Escape", async () => {
    mockViewport(true);
    const user = userEvent.setup();
    setup();
    await user.click(screen.getByRole("button", { name: /open navigation menu/i }));
    await screen.findByRole("navigation", { name: /main navigation/i });
    await user.keyboard("{Escape}");
    await waitFor(() => expect(screen.queryByRole("link", { name: "About" })).toBeNull());
  });

  it("returns focus to the menu button after Escape (content-gaps Req 15.1)", async () => {
    mockViewport(true);
    const user = userEvent.setup();
    setup();
    const button = screen.getByRole("button", { name: /open navigation menu/i });
    await user.click(button);
    await screen.findByRole("navigation", { name: /main navigation/i });
    await user.keyboard("{Escape}");
    await waitFor(() => expect(document.activeElement).toBe(button));
  });
});

describe("SiteHeader nested navigation and styles", () => {
  function setupNested() {
    return render(
      <MemoryRouter>
        <SiteHeader navItems={nested} currentPath="/" title="SSASR" />
      </MemoryRouter>,
    );
  }

  it("collapses at the 1024px breakpoint", () => {
    expect(HEADER_COLLAPSE_QUERY).toBe("(max-width:1024px)");
    mockViewport(false);
    setupNested();
    expect(window.matchMedia).toHaveBeenCalledWith(HEADER_COLLAPSE_QUERY);
  });

  // Updated in place by ssasr-left-nav: the desktop dropdowns were removed (Requirement 3.1);
  // sub-items are listed in the LeftNav on desktop and in the drawer on smaller screens.
  it("renders only the top-level links on desktop, with no dropdowns", () => {
    mockViewport(false);
    setupNested();
    expect(screen.getByRole("link", { name: "Research" })).toHaveAttribute("href", "/research");
    expect(screen.queryByTestId("sub-menu")).toBeNull();
    expect(screen.queryByRole("link", { name: "Plants" })).toBeNull();
    expect(screen.queryByRole("link", { name: "Humans" })).toBeNull();
    expect(document.querySelector("[data-has-submenu]")).toBeNull();
  });

  it("defines no hover or focus-within dropdown rules on desktop", () => {
    mockViewport(false);
    setupNested();
    const css = Array.from(document.querySelectorAll("style"))
      .map((s) => s.textContent + Array.from((s as HTMLStyleElement).sheet?.cssRules ?? []).map((r) => r.cssText).join(""))
      .join("");
    expect(css).not.toMatch(/:hover\s*>\s*ul/);
    expect(css).not.toMatch(/:focus-within\s*>\s*ul/);
  });

  // Updated in place for the layout spec (Requirement 17.3): the drawer lists the header items only; their child pages
  // are in the left navigation.
  it("lists only the header items in the drawer on smaller screens", async () => {
    mockViewport(true);
    setupNested();
    await userEvent.click(screen.getByRole("button", { name: /open navigation menu/i }));
    const drawer = await screen.findByRole("presentation");
    expect(within(drawer).getByRole("link", { name: "Research" })).toHaveAttribute("href", "/research");
    expect(within(drawer).queryByRole("link", { name: "Plants" })).toBeNull();
    expect(within(drawer).queryByRole("link", { name: "Humans" })).toBeNull();
  });

  it("applies orange/bold style to the selected link and default grey otherwise", () => {
    mockViewport(false);
    setupNested();
    const home = screen.getByRole("link", { name: "Home" });
    const other = screen.getByRole("link", { name: "Research" });
    expect(getComputedStyle(home).color).toBe("rgb(255, 120, 0)");
    expect(getComputedStyle(home).fontWeight).toBe("700");
    expect(getComputedStyle(other).color).toBe("rgb(157, 156, 156)");
  });

  it("aligns the menu toggler to the right of the logo row", () => {
    mockViewport(true);
    setupNested();
    const button = screen.getByRole("button", { name: /open navigation menu/i });
    expect(getComputedStyle(button).marginLeft).toBe("auto");
    const row = button.parentElement as HTMLElement;
    expect(getComputedStyle(row).alignItems).toBe("center");
    expect(getComputedStyle(row).flexDirection).toBe("row");
  });

  it("lists the header items in order in the drawer, with no nested list, and closes on a link", async () => {
    mockViewport(true);
    const user = userEvent.setup();
    setupNested();
    await user.click(screen.getByRole("button", { name: /open navigation menu/i }));
    const nav = await screen.findByRole("navigation", { name: /main navigation/i });
    expect(within(nav).getAllByRole("link").map((l) => l.textContent)).toEqual(["Home", "Research"]);
    expect(nav.querySelectorAll("ul ul")).toHaveLength(0);
    await user.click(within(nav).getByRole("link", { name: "Research" }));
    await waitFor(() => expect(screen.queryByRole("navigation", { name: /main navigation/i })).toBeNull());
  });
});

describe("SiteHeader motion", () => {
  /** matchMedia mock that answers each query separately. */
  function mockQueries({ mobile = false, reduce = false }: { mobile?: boolean; reduce?: boolean }) {
    window.matchMedia = vi.fn().mockImplementation((query: string) => ({
      matches: query === HEADER_COLLAPSE_QUERY ? mobile : query.includes("prefers-reduced-motion") ? reduce : false,
      media: query,
      onchange: null,
      addListener: vi.fn(),
      removeListener: vi.fn(),
      addEventListener: vi.fn(),
      removeEventListener: vi.fn(),
      dispatchEvent: vi.fn(),
    })) as unknown as typeof window.matchMedia;
  }
  function setupMotion(currentPath = "/") {
    return render(
      <MemoryRouter>
        <SiteHeader navItems={nested} currentPath={currentPath} title="SSASR" />
      </MemoryRouter>,
    );
  }
  const allCss = () =>
    Array.from(document.querySelectorAll("style"))
      .map((s) => s.textContent + Array.from((s as HTMLStyleElement).sheet?.cssRules ?? []).map((r) => r.cssText).join(""))
      .join("");
  /** CSS rule text for an element's emotion class and a pseudo selector suffix, e.g. "::before". */
  function ruleFor(el: Element, suffix: string): string {
    const css = allCss().replace(/\s+/g, " ");
    return [...el.classList]
      .map((c) => {
        const m = css.match(new RegExp(`\\.${c}${suffix.replace(/[:]/g, "\\:")}\\s*\\{([^}]*)\\}`));
        return m ? m[1] : "";
      })
      .join(" ");
  }

  // Updated in place by ssasr-left-nav: the three dropdown-slide tests were replaced by this one,
  // because the desktop dropdowns (and their motion) were removed.
  it("has no dropdown to animate on desktop, with or without reduced motion", () => {
    for (const reduce of [false, true]) {
      cleanup();
      mockQueries({ reduce });
      setupMotion();
      expect(screen.queryByTestId("sub-menu")).toBeNull();
      expect(allCss()).not.toMatch(/translate[XY]\(-?8px\)/);
    }
  });

  it("transitions the link color in 200ms, also under reduced motion", () => {
    for (const reduce of [false, true]) {
      cleanup();
      mockQueries({ reduce });
      setupMotion();
      expect(getComputedStyle(screen.getByRole("link", { name: "Research" })).transition).toContain("color 200ms");
    }
  });

  it("shows the active indicator on the selected link only, with a transform transition", () => {
    mockQueries({});
    setupMotion("/");
    const selected = ruleFor(screen.getByRole("link", { name: "Home" }), "::before");
    const other = ruleFor(screen.getByRole("link", { name: "Research" }), "::before");
    expect(selected).toContain("scaleX(1)");
    expect(selected).toContain("transform 200ms");
    expect(other).toContain("scaleX(0)");
  });

  it("does not animate the indicator under reduced motion", () => {
    mockQueries({ reduce: true });
    setupMotion("/");
    expect(ruleFor(screen.getByRole("link", { name: "Home" }), "::before")).toMatch(/transition:\s*none/);
  });

  it("keeps aria-current and the link set unchanged", () => {
    mockQueries({});
    setupMotion("/");
    expect(screen.getByRole("link", { name: "Home" })).toHaveAttribute("aria-current", "page");
    expect(screen.getAllByRole("link").map((l) => l.textContent)).toContain("Research");
  });

  it("opens the drawer with the theme enter duration, and closes it when a link is activated", async () => {
    mockQueries({ mobile: true });
    setupMotion();
    await userEvent.click(screen.getByRole("button", { name: /open navigation menu/i }));
    const paper = await waitFor(() => {
      const el = document.querySelector(".MuiDrawer-paper") as HTMLElement | null;
      if (!el) throw new Error("drawer not open");
      return el;
    });
    expect(paper.style.transition).toContain(`${theme.transitions.duration.enteringScreen}ms`);
    await userEvent.click(within(paper).getByRole("link", { name: "Research" }));
    await waitFor(() => expect(document.querySelector(".MuiDrawer-paper")).toBeNull());
  });

  it("opens the drawer with no transition under reduced motion", async () => {
    mockQueries({ mobile: true, reduce: true });
    setupMotion();
    await userEvent.click(screen.getByRole("button", { name: /open navigation menu/i }));
    const paper = await waitFor(() => {
      const el = document.querySelector(".MuiDrawer-paper") as HTMLElement | null;
      if (!el) throw new Error("drawer not open");
      return el;
    });
    expect(paper.style.transition).toContain("0ms");
    expect(paper.style.transition).not.toContain("225ms");
  });

  it("keeps every duration within the limits in the requirements", () => {
    const d = theme.transitions.duration;
    expect(d.shorter).toBeLessThanOrEqual(250); // link hover
    expect(d.shorter).toBeLessThanOrEqual(200); // dropdown
    expect(d.enteringScreen).toBeLessThanOrEqual(300); // drawer
    expect(d.leavingScreen).toBeLessThanOrEqual(300);
  });
});

// F-007: the header used to scroll away and then jump back as position: fixed once the page passed a
// threshold (the hero on the home page). It is now pinned from the first pixel with position: sticky.
describe("SiteHeader pinning (F-007)", () => {
  function setScrollY(y: number) {
    Object.defineProperty(window, "scrollY", { configurable: true, writable: true, value: y });
  }
  afterEach(() => setScrollY(0));

  function setupPinned() {
    mockViewport(false);
    return render(
      <MemoryRouter>
        <SiteHeader navItems={items} currentPath="/" title="SSASR" />
      </MemoryRouter>,
    );
  }

  it("pins the header with a sticky wrapper and never switches it to position: fixed", () => {
    const { container } = setupPinned();
    const header = container.querySelector("header") as HTMLElement;
    const wrapper = header.parentElement as HTMLElement;
    expect(getComputedStyle(wrapper).position).toBe("sticky");
    expect(getComputedStyle(wrapper).top).toBe("0px");
    for (const y of [0, 50, 2000]) {
      setScrollY(y);
      fireEvent.scroll(window);
      expect(getComputedStyle(header).position).toBe("relative");
      // No placeholder height is reserved; the header keeps its own place in the layout.
      expect(wrapper.style.minHeight).toBe("");
    }
  });

  it("shows the shadow as soon as the page is scrolled, and removes it at the top", () => {
    const { container } = setupPinned();
    const header = container.querySelector("header") as HTMLElement;
    expect(header).toHaveAttribute("data-sticky", "false");
    setScrollY(1);
    fireEvent.scroll(window);
    expect(header).toHaveAttribute("data-sticky", "true");
    expect(getComputedStyle(header).boxShadow).not.toBe("none");
    setScrollY(0);
    fireEvent.scroll(window);
    expect(header).toHaveAttribute("data-sticky", "false");
  });
});
