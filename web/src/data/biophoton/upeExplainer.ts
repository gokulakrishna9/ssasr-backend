/**
 * UPE explainer sections for the UPE Technology page (content-gaps Req 8).
 * Source: project_docs/.../2603/upe_explainer.txt, with the voice-over script for dark chambers.
 * Reworded for the claim rules (Req 8.3, 12):
 * - "Non-invasive diagnostics" and "Early disease detection potential" became research questions;
 * - "Limited clinical validation" became "Little validation in human studies so far";
 * - "Present in all living systems" became "Present in living systems";
 * - application items are framed as research areas, not uses;
 * - the "Emerging innovations" list (wearable sensors and others) is left out.
 * The photon-rate figure on the page is unchanged until the content owner picks one (Req 8.4).
 */
const upeExplainer = {
  characteristics: {
    heading: "Key characteristics",
    items: [
      "Extremely low intensity",
      "Not visible to the naked eye",
      "Needs highly sensitive detectors",
      "Present in living systems",
    ],
  },
  origin: {
    items: [
      "Reactive oxygen species (ROS)",
      "Oxidative metabolic reactions",
      "Lipid peroxidation",
      "Excited molecular states",
    ],
  },
  detection: {
    heading: "Detection technologies",
    items: [
      "Photomultiplier tubes (PMTs)",
      "EMCCD and cooled CCD cameras",
      "Single-photon detectors",
      "Dark chambers that shut out ambient light",
      "Computational signal processing",
    ],
  },
  applications: {
    heading: "Research application areas",
    intro: "These are areas of active research. None of them is an established application of UPE yet.",
    groups: [
      {
        heading: "Biomedical research",
        items: [
          "UPE as a research indicator of oxidative stress",
          "Studies of real-time metabolic activity",
          "Whether UPE can be measured without taking samples, and what it reflects",
          "Whether UPE changes with physiological state",
          "Studies of cancer cell differentiation, skin oxidative stress, mitochondrial activity and drug response",
        ],
      },
      {
        heading: "Agricultural research",
        items: [
          "Seed viability",
          "Crop stress",
          "Plant growth",
          "Quality of herbal medicines",
        ],
      },
    ],
  },
  limitations: {
    heading: "Limitations",
    items: [
      "The signal is extremely weak",
      "Measurements are prone to noise and interference",
      "Methods are not yet standardised across laboratories",
      "Little validation in human studies so far",
    ],
  },
};

export default upeExplainer;
