import { useEffect, useRef, useState } from "react";
import { Link as RouterLink } from "react-router-dom";
import Box from "@mui/material/Box";
import Drawer from "@mui/material/Drawer";
import IconButton from "@mui/material/IconButton";
import useMediaQuery from "@mui/material/useMediaQuery";
import MenuIcon from "@mui/icons-material/Menu";
import { useTheme } from "@mui/material/styles";
import type { Theme } from "@mui/material/styles";
import type { NavItem } from "../data/types";
import { HEADER_COLLAPSE_QUERY, tokens } from "../theme/theme";
import { mergeSx } from "../layout/sx";
import { LAYOUT } from "../layout/tokens";
import type { WithSx } from "../layout/types";
import { useReducedMotion } from "../utils/useReducedMotion";
import ComponentImage from "../cms/components/ComponentImage";
import type { ChromePart } from "../cms/api/siteChrome";
import { ChromeItemView, LOGO_HEIGHTS } from "./SiteChromeParts";

export interface SiteHeaderProps extends WithSx {
  navItems: NavItem[];
  currentPath: string;
  /** Optional site title; used as the logo's alt text. */
  title?: string;
  /**
   * The published header (layout spec, Requirement 15): its Logo replaces the built-in logo, its Title shows beside
   * it, and its Extra_Items sit before the menu. Without it, or for a part it leaves out, the header is as before.
   */
  chrome?: ChromePart | null;
  /** The admin preview sets the screen size itself; on the website the header follows the window. */
  collapsed?: boolean;
}

const LOGO_SRC = "/assets/images/logo.png";

/**
 * True when the item is the current page, when the path is under the item's activePrefix, or when
 * one of its child pages is current, so a header item stays highlighted on its child pages.
 */
function isCurrentItem(item: NavItem, currentPath: string): boolean {
  if (item.path === currentPath) return true;
  const prefix = item.activePrefix;
  if (prefix !== undefined && (currentPath === prefix || currentPath.startsWith(`${prefix}/`))) return true;
  return (item.subItems ?? []).some((sub) => isCurrentItem(sub, currentPath));
}

function ariaCurrent(item: NavItem, currentPath: string): "page" | "true" | undefined {
  if (item.path === currentPath) return "page";
  return isCurrentItem(item, currentPath) ? "true" : undefined;
}

export default function SiteHeader({ navItems, currentPath, title, chrome, collapsed: forcedCollapsed, sx }: SiteHeaderProps) {
  const windowCollapsed = useMediaQuery(HEADER_COLLAPSE_QUERY);
  const collapsed = forcedCollapsed ?? windowCollapsed;
  const chromeLogo = chrome?.logo;
  const chromeTitle = chrome?.title;
  const extras = chrome?.extras ?? [];
  const reduceMotion = useReducedMotion();
  const theme = useTheme();
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [scrolled, setScrolled] = useState(false);
  const headerRef = useRef<HTMLElement | null>(null);

  // The header is always pinned (see the sticky wrapper below); scrolling only toggles its shadow.
  useEffect(() => {
    const update = () => setScrolled(window.scrollY > 0);
    update();
    window.addEventListener("scroll", update, { passive: true });
    return () => window.removeEventListener("scroll", update);
  }, [currentPath]);

  const closeDrawer = () => setDrawerOpen(false);

  const linkBase = {
    display: "block",
    textDecoration: "none",
    color: tokens.navDefault,
    // A color change is not motion, so it stays under reduced motion.
    transition: (t: Theme) => t.transitions.create("color", { duration: t.transitions.duration.shorter }),
    "&:hover": { color: tokens.navHover },
  } as const;
  const toggler = collapsed && (
    <IconButton
      aria-label="open navigation menu"
      onClick={() => setDrawerOpen(true)}
      size="large"
      sx={{ color: tokens.navHover, ml: "auto" }}
    >
      <MenuIcon />
    </IconButton>
  );

  return (
    // The wrapper is sticky (its parent is the full-height Stage), so the header stays pinned at the
    // top from the first pixel of scrolling and never leaves its place in the layout (F-007).
    <Box
      sx={mergeSx(
        { position: "sticky", top: 0, zIndex: (t: Theme) => t.zIndex.appBar, width: "100%" },
        sx,
      )}
    >
      <Box
        component="header"
        ref={headerRef}
        data-sticky={scrolled ? "true" : "false"}
        sx={{
          backgroundColor: "#ffffff",
          position: "relative",
          width: "100%",
          maxWidth: LAYOUT.stageWidth,
          mx: "auto",
          // The shadow separates the header from content scrolling under it.
          boxShadow: scrolled ? "0 0 25px rgba(0,0,0,0.1)" : "none",
        }}
      >
        <Box
          data-header-row
          sx={{
            display: "flex",
            // Logo and menu share one row at every width; the logo shrinks below xl to make room (F-004).
            alignItems: "center",
            flexDirection: "row",
            py: collapsed ? { xs: 1.5, sm: 1 } : 1.5,
            px: 2,
          }}
        >
          <Box
            component={RouterLink}
            to="/"
            data-header-home=""
            sx={{
              display: "inline-flex",
              alignItems: "center",
              alignSelf: "center",
              gap: 1.5,
              textDecoration: "none",
              color: tokens.navHover,
              // With a Title the link may shrink, and the Title is cut with an ellipsis (Requirement 15.11).
              flex: chromeTitle ? "0 1 auto" : "0 0 auto",
              minWidth: 0,
            }}
          >
            {chromeLogo ? (
              <ComponentImage
                image={chromeLogo.image}
                fallbackAlt={title ?? "SSASR"}
                sx={{
                  display: "block",
                  width: "auto",
                  maxWidth: "100%",
                  flexShrink: 0,
                  // The chosen height from lg; 48px at most below it, and the small height on phones and tablets.
                  height: collapsed
                    ? LOGO_HEIGHTS.SMALL
                    : { xs: Math.min(LOGO_HEIGHTS[chromeLogo.height], 48), lg: LOGO_HEIGHTS[chromeLogo.height] },
                }}
              />
            ) : (
              <Box
                component="img"
                src={LOGO_SRC}
                alt={title ?? "SSASR"}
                sx={{
                  display: "block",
                  maxWidth: "100%",
                  width: "auto",
                  height: "auto",
                  flexShrink: 0,
                  // Desktop: 48px below lg so the menu fits beside it at 1025px, 64px from lg, 80px from xl.
                  maxHeight: collapsed ? { xs: 44, sm: 56 } : { xs: 48, lg: 64, xl: 80 },
                }}
              />
            )}
            {chromeTitle && (
              <Box
                component="span"
                data-header-title=""
                sx={{
                  minWidth: 0,
                  overflow: "hidden",
                  textOverflow: "ellipsis",
                  whiteSpace: "nowrap",
                  fontWeight: 700,
                  fontSize: collapsed ? "1rem" : { xs: "1.0625rem", lg: "1.25rem" },
                  lineHeight: 1.2,
                }}
              >
                {chromeTitle.text}
              </Box>
            )}
          </Box>
          {!collapsed && extras.length > 0 && (
            <Box
              data-header-extras=""
              sx={{ display: "flex", alignItems: "center", gap: 2, ml: 3, minWidth: 0, flex: "0 1 auto", overflow: "hidden", color: tokens.navDefault }}
            >
              {extras.map((item) => (
                <Box key={item.id} data-chrome-item={item.kind} sx={{ minWidth: 0, maxWidth: 240, flex: "0 1 auto" }}>
                  <ChromeItemView item={item} oneLine />
                </Box>
              ))}
            </Box>
          )}
          {toggler}

        {!collapsed && (
          <Box
            component="nav"
            aria-label="main navigation"
            // The menu keeps its width; the Title and the Extra_Items give way first.
            sx={{ flex: "1 0 auto", minWidth: 0, display: "flex", justifyContent: "flex-end" }}
          >
            <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0, display: "flex" }}>
              {/* Links only, without dropdowns (Requirement 17.3, Q20); child pages are in the LeftNav (ssasr-left-nav). */}
              {navItems.map((item) => {
                const selected = isCurrentItem(item, currentPath);
                return (
                  <Box component="li" key={`${item.path}|${item.label}`} sx={{ position: "relative" }}>
                    <Box
                      component={RouterLink}
                      to={item.path}
                      aria-current={ariaCurrent(item, currentPath)}
                      sx={{
                        ...linkBase,
                        p: "12px",
                        whiteSpace: "nowrap",
                        color: selected ? tokens.accentOrange : tokens.navDefault,
                        fontWeight: selected ? 700 : 400,
                        // The border keeps its space for every link; the bar grows over it from the left.
                        position: "relative",
                        borderBottom: "3px solid transparent",
                        "&::before": {
                          content: '""',
                          position: "absolute",
                          left: 0,
                          right: 0,
                          bottom: "-3px",
                          height: "3px",
                          backgroundColor: tokens.accentOrange,
                          transformOrigin: "left",
                          transform: selected ? "scaleX(1)" : "scaleX(0)",
                          transition: reduceMotion
                            ? "none"
                            : (t: Theme) => t.transitions.create("transform", { duration: t.transitions.duration.shorter }),
                        },
                        "&:hover": { color: selected ? tokens.accentOrange : tokens.navHover },
                      }}
                    >
                      {item.label}
                    </Box>
                  </Box>
                );
              })}
            </Box>
          </Box>
        )}
        </Box>
      </Box>

      {collapsed && (
        <Drawer
          anchor="top"
          open={drawerOpen}
          onClose={closeDrawer}
          transitionDuration={
            reduceMotion
              ? 0
              : { enter: theme.transitions.duration.enteringScreen, exit: theme.transitions.duration.leavingScreen }
          }
          PaperProps={{ sx: { width: "100%", backgroundColor: "#ffffff" } }}
        >
          {/* Header items only (Requirement 17.3): their child pages are in the left navigation. */}
          <Box component="nav" aria-label="main navigation" sx={{ width: "100%" }}>
            <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0 }}>
              {navItems.map((item) => {
                const selected = isCurrentItem(item, currentPath);
                return (
                  <Box
                    component="li"
                    key={`${item.path}|${item.label}`}
                    sx={{ borderBottom: "1px solid #ddd" }}
                  >
                    <Box
                      component={RouterLink}
                      to={item.path}
                      onClick={closeDrawer}
                      aria-current={ariaCurrent(item, currentPath)}
                      sx={{
                        ...linkBase,
                        p: "14px",
                        color: selected ? tokens.accentOrange : tokens.navDefault,
                        fontWeight: selected ? 700 : 400,
                      }}
                    >
                      {item.label}
                    </Box>
                  </Box>
                );
              })}
            </Box>
          </Box>
          {/* On phones and tablets the Extra_Items move here, after the menu (Requirement 15.11). */}
          {extras.length > 0 && (
            <Box component="ul" data-drawer-extras="" aria-label="More from SSASR" sx={{ listStyle: "none", m: 0, p: "8px 14px 14px", display: "flex", flexDirection: "column", gap: 1.5, color: tokens.navDefault }}>
              {extras.map((item) => (
                <Box component="li" key={item.id} data-chrome-item={item.kind} sx={{ minWidth: 0, overflowWrap: "anywhere" }}>
                  <ChromeItemView item={item} onNavigate={closeDrawer} />
                </Box>
              ))}
            </Box>
          )}
        </Drawer>
      )}
    </Box>
  );
}
