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

export interface SiteHeaderProps extends WithSx {
  navItems: NavItem[];
  currentPath: string;
  /** Optional site title; used as the logo's alt text. */
  title?: string;
}

const LOGO_SRC = "/assets/images/logo.png";

/**
 * True when the item is the current page, when the path is under the item's activePrefix, or when
 * one of its sub-items (at any depth) is current, so a menu stays highlighted on its sub-pages.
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

export default function SiteHeader({ navItems, currentPath, title, sx }: SiteHeaderProps) {
  const collapsed = useMediaQuery(HEADER_COLLAPSE_QUERY);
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
  /** Drawer entries nest inline, one level of indentation per depth. */
  const renderDrawerSubItems = (items: NavItem[]) => (
    <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0, ml: "30px", borderLeft: "3px solid #eee" }}>
      {items.map((sub) => (
        <Box component="li" key={`${sub.path}|${sub.label}`}>
          <Box
            component={RouterLink}
            to={sub.path}
            onClick={closeDrawer}
            aria-current={ariaCurrent(sub, currentPath)}
            sx={{ ...linkBase, p: "14px" }}
          >
            {sub.label}
          </Box>
          {sub.subItems && sub.subItems.length > 0 && renderDrawerSubItems(sub.subItems)}
        </Box>
      ))}
    </Box>
  );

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
          <RouterLink to="/" style={{ display: "inline-block", alignSelf: "center", flexShrink: 0 }}>
            <Box
              component="img"
              src={LOGO_SRC}
              alt={title ?? "SSASR"}
              sx={{
                display: "block",
                maxWidth: "100%",
                width: "auto",
                height: "auto",
                // Desktop: 48px below lg so the menu fits beside it at 1025px, 64px from lg, 80px from xl.
                maxHeight: collapsed ? { xs: 44, sm: 56 } : { xs: 48, lg: 64, xl: 80 },
              }}
            />
          </RouterLink>
          {toggler}

        {!collapsed && (
          <Box
            component="nav"
            aria-label="main navigation"
            sx={{ flex: 1, minWidth: 0, display: "flex", justifyContent: "flex-end" }}
          >
            <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0, display: "flex" }}>
              {/* Desktop shows the top-level links only; Section pages are in the LeftNav (ssasr-left-nav). */}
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
          <Box component="nav" aria-label="main navigation" sx={{ width: "100%" }}>
            <Box component="ul" sx={{ listStyle: "none", m: 0, p: 0 }}>
              {navItems.map((item) => {
                const selected = isCurrentItem(item, currentPath);
                const subItems = item.subItems ?? [];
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
                    {subItems.length > 0 && renderDrawerSubItems(subItems)}
                  </Box>
                );
              })}
            </Box>
          </Box>
        </Drawer>
      )}
    </Box>
  );
}
