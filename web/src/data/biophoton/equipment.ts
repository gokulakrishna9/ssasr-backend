import type { Equipment, EquipmentStatus } from "./types";

/** Visible text for each equipment status (content-gaps Req 4.1). */
export const equipmentStatusLabels: Record<EquipmentStatus, string> = {
  operational: "In use",
  required: "Needed",
  upgrade: "Upgrade needed",
};

/**
 * SSASR research equipment (content-gaps Req 4).
 * - "operational" items are the instruments already listed in facilities.ts.
 * - "required" items are the former inline list on the Equipment page (WEBPAGE DESIGN.docx §17).
 *   Their facility is assigned by kind of instrument; the content owner may correct it.
 * No costs or funding figures: they need the owner's approval (Req 4.3).
 * The dark box temperature follows facilities.ts until open decision Q3 is answered.
 */
const equipment: Equipment[] = [
  {
    id: "pmt-52mm",
    name: "52mm Photomultiplier Tubes (PMTs)",
    function: "High-sensitivity photon detection",
    facility: "bpe-lab",
    researchApplications: ["Ultra-weak photon emission measurement"],
    currentStatus: "operational",
  },
  {
    id: "dark-boxes",
    name: "Custom-built dark boxes",
    function: "Cooled to -23.5°C to eliminate thermal noise",
    facility: "bpe-lab",
    researchApplications: ["Ultra-weak photon emission measurement"],
    currentStatus: "operational",
  },
  {
    id: "cryogenic-ccd",
    name: "Cryogenic full-frame CCD cameras",
    function: "2D in-vivo biophoton imaging",
    facility: "bpe-lab",
    researchApplications: ["UPE imaging"],
    currentStatus: "operational",
  },
  {
    id: "bandpass-filters",
    name: "Bandpass optical filters",
    function: "Spectral UPE characterisation",
    facility: "bpe-lab",
    researchApplications: ["Spectral UPE"],
    currentStatus: "operational",
    projectsEnabled: ["upe-plant-stress"],
  },
  {
    id: "polyhouse",
    name: "Polyhouse facility",
    function: "Standardised cultivation of experimental plant models (Arabidopsis thaliana)",
    facility: "bpe-lab",
    currentStatus: "operational",
    projectsEnabled: ["upe-plant-stress"],
  },
  {
    id: "andor-bc43",
    name: "Oxford Instruments Andor BC43 sCMOS camera system (accessed via Palacký University collaboration)",
    function: "High-resolution biological imaging",
    facility: "imaging-facility",
    currentStatus: "operational",
  },
  {
    id: "biosafety-cabinet",
    name: "Merci Class II biosafety cabinet",
    function: "Cell culture work",
    facility: "molecular-biology-facility",
    currentStatus: "operational",
  },
  {
    id: "olympus-ckx53",
    name: "Olympus CKX53 inverted microscope",
    function: "Cell observation",
    facility: "molecular-biology-facility",
    currentStatus: "operational",
  },
  { id: "pmt-detectors", name: "Photomultiplier detectors", facility: "bpe-lab", currentStatus: "required" },
  { id: "emccd-imaging", name: "EM-CCD / scientific CCD imaging systems", facility: "imaging-facility", currentStatus: "required" },
  { id: "optical-filters", name: "Optical filters", facility: "spectroscopy-facility", currentStatus: "required" },
  { id: "spectrometers", name: "Spectrometers", facility: "spectroscopy-facility", currentStatus: "required" },
  { id: "integrating-sphere", name: "Integrating-sphere systems", facility: "spectroscopy-facility", currentStatus: "required" },
  { id: "dark-chambers", name: "Dark chambers", facility: "bpe-lab", currentStatus: "required" },
  { id: "environmental-control", name: "Environmental control systems", facility: "bpe-lab", currentStatus: "required" },
  {
    id: "workstations-gpu",
    name: "Computational workstations and GPU infrastructure",
    facility: "computational-facility",
    currentStatus: "required",
  },
  { id: "data-storage", name: "Data storage", facility: "computational-facility", currentStatus: "required" },
];

export default equipment;
