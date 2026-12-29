import type { ResearchDirection, RoadmapRow } from "./types";

/**
 * Future Research Directions page (content-gaps Req 7).
 * Source: project_docs/.../Future Research Directions.docx, directions I to VII, with:
 * - "investment rationale" and "funding enables" passages left out (Req 7.5, Req 2);
 * - Claim_List terms avoided (Req 12): "Non-Invasive Optical Plant Stress Observatory" became
 *   "Optical Plant Stress Observatory";
 * - collaboration partners taken from the source's "Who should collaborate with SSASR?" table.
 * Directions VIII to XV of the source (standardisation, EM-CCD, human biophotonics, exposome,
 * mitochondria, food, environment, digital twin) are not included yet.
 */

export const futureDirectionsIntro = {
  subtitle: "From scientific discovery to next-generation biological measurement",
  paragraphs: [
    "Biological systems continuously generate physical and biochemical signals that are difficult to observe using conventional approaches. SSASR plans an interdisciplinary research programme to investigate whether extremely weak optical signals can be turned into reproducible, quantitative and biologically interpretable measurements.",
    "The programme focuses on the step from photon detection to biological information. That needs advances in instrumentation, spectral measurement, imaging, molecular validation, computational analysis and collaboration.",
  ],
  plannedNote:
    "These are planned research directions. They describe what SSASR intends to study, not current capabilities or results.",
  pathway: ["Detection", "Spectral characterisation", "Imaging", "Biological validation", "AI interpretation", "Application-specific validation"],
};

export const researchDirections: ResearchDirection[] = [
  {
    id: "advanced-detection",
    title: "Advanced Ultra-Weak Photon Detection",
    question:
      "UPE signals are extremely weak and can be overwhelmed by environmental photons, electronic noise and experimental artefacts.",
    objective:
      "Develop a standardised, high-sensitivity UPE measurement platform for reproducible photon counting, temporal kinetics, spectral characterisation, environmental control, automated acquisition, calibration, background subtraction and cross-experiment normalisation.",
    platform:
      "SSASR Advanced UPE Measurement Platform: detector, optics, dark chamber, control electronics, acquisition software and calibration.",
    collaborationNeeded:
      "Photodetector manufacturers, optical companies, spectroscopy laboratories, instrumentation companies, electronics engineers and computational scientists.",
    evidenceLevel: 2,
  },
  {
    id: "multispectral-upe",
    title: "Multispectral UPE",
    question:
      "A single photon count shows how much emission occurs. Can spectral information indicate which processes contribute to it?",
    objective:
      "Move from total photon counts to spectral fingerprints, building a library of spectral responses to stress, developmental stage, treatment and environmental conditions.",
    platform:
      "A 400 to 900+ nm multispectral UPE platform with narrow-band filters, detector characterisation, spectral calibration, automated filter switching, temporal-spectral acquisition and machine-readable datasets.",
    collaborationNeeded: "Biophysics laboratories (method development) and photonics companies (instrumentation).",
    evidenceLevel: 2,
  },
  {
    id: "upe-imaging",
    title: "UPE Imaging",
    question: "Where is the light emitted, when does it appear, and how does the spatial pattern change?",
    objective:
      "Move from measuring how much light is emitted to mapping where and when it appears, for research on plant stress mapping, wound response, oxidative stress mapping, developmental biology, tissue research and biological phenotyping.",
    platform:
      "SSASR Multispectral UPE Imaging System: an ultra-low-noise scientific camera (EM-CCD or equivalent), optical filtering, a dark chamber, controlled illumination, environmental monitoring, automated image acquisition and an image-processing pipeline.",
    collaborationNeeded: "Detector manufacturers (sensor development) and photonics companies (instrumentation).",
    evidenceLevel: 1,
  },
  {
    id: "molecular-validation",
    title: "UPE and Molecular Biology",
    question:
      "Photon emission alone does not establish a molecular mechanism. Which molecular and physiological processes correspond to specific optical signatures?",
    objective:
      "Combine UPE with independent measurements of reactive oxygen species, lipid peroxidation, antioxidant activity, transcriptomics, proteomics and metabolomics, so that a spectral-temporal UPE pattern can be linked to a measurable oxidative and molecular phenotype.",
    platform: "A combined UPE and molecular measurement workflow.",
    collaborationNeeded: "Biotechnology companies and molecular biology laboratories (molecular validation).",
    evidenceLevel: 1,
  },
  {
    id: "ai-interpretation",
    title: "UPE Signal Interpretation with AI",
    question:
      "UPE datasets contain temporal, spectral and spatial features, intensity distributions, decay kinetics and treatment-specific patterns. Can computational analysis interpret them?",
    objective:
      "Develop algorithms for feature extraction, pattern recognition, classification and prediction, including stress classification, spectral clustering, anomaly detection, temporal trajectory analysis, image segmentation and treatment-response classification.",
    platform:
      "AI-Biophotonics Research Engine, combining photon data, images, spectra, environmental variables and molecular measurements.",
    collaborationNeeded: "AI companies (signal interpretation) and computational scientists.",
    evidenceLevel: 1,
  },
  {
    id: "plant-phenotyping",
    title: "Digital Plant Phenotyping",
    question:
      "Can different stressors produce distinguishable optical patterns, and can optical measurements predict later physiological damage?",
    objective:
      "Investigate whether plants can be phenotyped earlier and continuously rather than at isolated time points, and whether optical phenotyping can assist crop-breeding research.",
    platform:
      "Optical Plant Stress Observatory, combining UPE, multispectral, RGB and thermal imaging, environmental sensors, growth measurements and AI.",
    collaborationNeeded: "Agricultural institutes (crop stress validation).",
    evidenceLevel: 1,
  },
  {
    id: "stress-signature-library",
    title: "UPE Stress Signature Library",
    question:
      "How do UPE responses differ across mechanical injury, drought, salinity, temperature, high irradiance, heavy metals, pollutants, pathogen-associated stress, nutrient stress and chemical exposure?",
    objective:
      "Create a standardised database of UPE responses that links plant genotype, stress condition and environmental parameters with UPE spectra, kinetics and images, and with ROS, lipid peroxidation, transcriptomic and phenotype data.",
    platform: "A curated multimodal biological photonics dataset.",
    collaborationNeeded: "Universities (joint research) and computational collaborators.",
    evidenceLevel: 1,
  },
];

/** UPE technology roadmap (developer brief §45, Table 46). */
export const upeRoadmap: RoadmapRow[] = [
  { current: "PMT-based UPE detection", next: "Improved detector and control", longerTerm: "Advanced photon measurement" },
  { current: "Bandpass filtering", next: "Higher spectral resolution", longerTerm: "Spectral fingerprinting" },
  { current: "Temporal UPE measurement", next: "Automated acquisition", longerTerm: "Real-time monitoring" },
  { current: "Plant UPE", next: "Multispectral UPE", longerTerm: "Plant phenotyping" },
  { current: "UPE data", next: "Machine learning", longerTerm: "Automated classification" },
  { current: "UPE with molecular biology", next: "Integrated validation", longerTerm: "Mechanistic biomarkers" },
  { current: "Single-point measurement", next: "UPE imaging", longerTerm: "Spatial biological mapping" },
  { current: "Laboratory system", next: "Prototype platform", longerTerm: "Application-specific systems" },
];

export const roadmapColumns = [
  { key: "current", label: "Current capability" },
  { key: "next", label: "Next development" },
  { key: "longerTerm", label: "Longer-term opportunity" },
] as const;
