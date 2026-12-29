import { render, screen, within } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { ThemeProvider } from "@mui/material/styles";
import { describe, expect, it } from "vitest";
import ProjectStatusChip from "../../components/biophoton/ProjectStatusChip";
import projects, { projectStatusLabels } from "../../data/biophoton/projects";
import type { ProjectStatus } from "../../data/biophoton/types";
import ResearchProjects from "../../pages/biophoton/ResearchProjects";
import { theme } from "../../theme/theme";

/** WCAG relative-luminance contrast ratio of two #rrggbb colors. */
function contrast(a: string, b: string): number {
  const lum = (hex: string) => {
    const [r, g, b2] = [1, 3, 5].map((i) => parseInt(hex.slice(i, i + 2), 16) / 255);
    const lin = (c: number) => (c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4);
    return 0.2126 * lin(r) + 0.7152 * lin(g) + 0.0722 * lin(b2);
  };
  const [hi, lo] = [lum(a), lum(b)].sort((x, y) => y - x);
  return (hi + 0.05) / (lo + 0.05);
}

const statuses = Object.keys(projectStatusLabels) as ProjectStatus[];

describe("project status (content-gaps Req 3)", () => {
  it("has a theme color pair for every status", () => {
    expect(Object.keys(theme.palette.projectStatus).sort()).toEqual([...statuses].sort());
  });

  it.each(statuses)("%s chip text has at least 4.5:1 contrast", (status) => {
    const { bg, text } = theme.palette.projectStatus[status];
    expect(contrast(text, bg)).toBeGreaterThanOrEqual(4.5);
  });

  it("gives every status its own background", () => {
    const bgs = statuses.map((s) => theme.palette.projectStatus[s].bg.toLowerCase());
    expect(new Set(bgs).size).toBe(bgs.length);
  });

  it("requires statusEvidence for pilot and translation projects (Req 3.5)", () => {
    const missing = projects
      .filter((p) => (p.status === "pilot" || p.status === "translation") && !p.statusEvidence?.trim())
      .map((p) => p.id);
    expect(missing).toEqual([]);
  });

  it("renders the status label on the chip", () => {
    render(
      <ThemeProvider theme={theme}>
        <ProjectStatusChip status="validation" label="Validation" />
      </ThemeProvider>,
    );
    expect(screen.getByText("Status: Validation")).toBeInTheDocument();
  });

  it("renders every project and shows a chip only for projects with a status (design A7)", () => {
    render(
      <ThemeProvider theme={theme}>
        <MemoryRouter>
          <ResearchProjects />
        </MemoryRouter>
      </ThemeProvider>,
    );
    for (const project of projects) {
      const heading = screen.getByRole("heading", { level: 2, name: project.title });
      const section = heading.closest("section") as HTMLElement;
      const chip = within(section).queryByText(/^Status: /);
      if (project.status) expect(chip).toHaveTextContent(projectStatusLabels[project.status]);
      else expect(chip).toBeNull();
    }
  });
});
