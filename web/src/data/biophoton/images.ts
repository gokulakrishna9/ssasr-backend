import type { CatalogImage } from "./types";

/**
 * Image catalogue for the new images in project_docs (content-gaps Req 13).
 * - Every entry starts with copyrightCleared: false (design A4), so nothing here is rendered yet.
 * - Alt text describes what each image shows. It was written by viewing the images, not from the
 *   file names. One file name is wrong: about_dr_pavel_professor_biophysics.png shows Dr. Ankush Prasad.
 * - `src` is where the web copy goes (public/ssasr-images/content/, made with tools/resize_images.py).
 *   Web copies are made only for cleared images, because everything in public/ ships with the build.
 * - Photos with a "GPS Map Camera" overlay list the crop that removes it (Req 13.3).
 */

const DOCS = "project_docs/product_description/SSASR webpage updates";
const web = (stem: string) => `/ssasr-images/content/${stem}.webp`;
const SSASR_PHOTO = "SSASR (supplied in project_docs); photographer not recorded";
const WATERMARK = "saiprakashana.org";
const THIRD_PARTY = "Published figure; source and rights to be identified";

/** Crop boxes for tools/resize_images.py --crop (fractions: left, top, right, bottom). Checked by viewing the cropped output. */
export const imageCrops: Record<string, string> = {
  "dr_gvp_with_studentds_and_research_scholers_two.jpeg": "0,0,1,0.62",
  "dr_gvp_with_studentds_three.jpeg": "0,0,1,0.62",
  "dr_gvp_with_students_in_lab_with_equipment.jpg": "0,0,1,0.69",
};

const images: CatalogImage[] = [
  // Researcher profile cards (their text belongs in researchers.ts bios, Req 13.7)
  {
    id: "profile-card-pospisil",
    src: web("about_dr_pavel_pospisil_professor_biophsics"),
    alt: "Profile card of Dr. Pavel Pospíšil, Professor in the Department of Biophysics, Palacký University Olomouc, with his photograph and a summary of his research on reactive oxygen species and oxidative stress",
    credit: "Profile card supplied to SSASR",
    sourceFile: `${DOCS}/IMAGES/about_dr_pavel_pospisil_professor_biophsics.png`,
    copyrightCleared: false,
  },
  {
    id: "profile-card-prasad",
    src: web("about_dr_pavel_professor_biophysics"),
    alt: "Profile card of Dr. Ankush Prasad, Associate Professor in the Department of Biophysics, Palacký University Olomouc, with his photograph and a summary of his research on oxidative signalling and skin biology",
    credit: "Profile card supplied to SSASR",
    sourceFile: `${DOCS}/IMAGES/about_dr_pavel_professor_biophysics.png`,
    copyrightCleared: false,
    identificationNote: "The file name says Dr. Pavel, but the card shows Dr. Ankush Prasad.",
  },

  // SSASR events and laboratory photographs
  {
    id: "classroom-group",
    src: web("all_faculty_research_scholers_in_class_room"),
    alt: "Nine faculty members and research scholars standing in a row in a classroom in front of a projection screen",
    credit: WATERMARK,
    watermark: WATERMARK,
    sourceFile: `${DOCS}/IMAGES/all_faculty_research_scholers_in_class_room.jpg`,
    copyrightCleared: false,
    identificationNote: "People not identified. Prof. Pavel Pospíšil may be among them. Confirm before publication.",
  },
  {
    id: "lab-visit-corridor",
    src: web("dr_gvp_dr_pavel_in_lab"),
    alt: "Visitors and staff talking in a laboratory with instruments on the benches",
    credit: WATERMARK,
    watermark: WATERMARK,
    sourceFile: `${DOCS}/IMAGES/dr_gvp_dr_pavel_in_lab.jpg`,
    copyrightCleared: false,
    identificationNote: "File name suggests Prof. G. V. Prabhakara Rao and Prof. Pavel Pospíšil. Confirm before publication.",
  },
  {
    id: "office-group",
    src: web("dr_gvp_faculty_students_and_research_scholers"),
    alt: "Faculty members, students and research scholars seated and standing together in an office",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/dr_gvp_faculty_students_and_research_scholers.jpeg`,
    copyrightCleared: false,
    identificationNote: "File name suggests Prof. G. V. Prabhakara Rao is present. Confirm names before publication.",
  },
  {
    id: "meeting-1",
    src: web("dr_gvp_with_studentds_and_research_scholers_two"),
    alt: "Research meeting around a glass table, with faculty and students in discussion",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/dr_gvp_with_studentds_and_research_scholers_two.jpeg`,
    copyrightCleared: false,
    identificationNote: "GPS Map Camera overlay: crop before use (imageCrops). Dated 27 August 2026. People not identified.",
  },
  {
    id: "meeting-2",
    src: web("dr_gvp_with_studentds_three"),
    alt: "Faculty and students in discussion across a glass table in an office",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/dr_gvp_with_studentds_three.jpeg`,
    copyrightCleared: false,
    identificationNote: "GPS Map Camera overlay: crop before use (imageCrops). Dated 27 August 2026. People not identified.",
  },
  {
    id: "dark-chamber-plant",
    src: web("dr_gvp_with_students_in_lab_with_equipment"),
    alt: "Researchers holding a potted plant at the open door of the dark chamber in the SSASR biophoton laboratory",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/dr_gvp_with_students_in_lab_with_equipment.jpg`,
    copyrightCleared: false,
    identificationNote:
      "GPS Map Camera overlay: crop before use (imageCrops). Dated 15 February 2025; possibly the same event as the cleared facility photo of that date. People not identified.",
  },
  {
    id: "dark-chamber-visit",
    src: web("dr_pavel_gvp_sir"),
    alt: "Two senior scientists standing beside the dark chamber instrument in the SSASR biophoton laboratory",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/dr_pavel_gvp_sir.jpeg`,
    copyrightCleared: false,
    identificationNote:
      "Possibly the same photo as the cleared 'Dr Pavel_GVP sir 30.3.26.jpeg' already used on the UPE Facility page. Check before adding.",
  },
  {
    id: "smsimsr-session",
    src: web("dr_pavel_students_presentation"),
    alt: "A visiting scientist speaking with students and faculty seated around a table in a meeting room",
    credit: WATERMARK,
    watermark: WATERMARK,
    sourceFile: `${DOCS}/IMAGES/dr_pavel_students_presentation.jpg`,
    copyrightCleared: false,
    identificationNote: "OCR shows SMSIMSR signage. File name suggests Prof. Pavel Pospíšil. Confirm before publication.",
  },
  {
    id: "mou-ceremony-1",
    src: web("sad_guru_one"),
    alt: "Stage ceremony with participants holding signed agreement documents beside Sadguru Sri Madhusudan Sai",
    credit: WATERMARK,
    watermark: WATERMARK,
    sourceFile: `${DOCS}/IMAGES/sad_guru_one.jpg`,
    copyrightCleared: false,
    identificationNote: "Probably the March 2026 Palacký University MOU. Confirm the event and names before publication.",
  },
  {
    id: "mou-ceremony-2",
    src: web("sadguru_three"),
    alt: "Two participants holding signed agreement documents on stage with Sadguru Sri Madhusudan Sai",
    credit: WATERMARK,
    watermark: WATERMARK,
    sourceFile: `${DOCS}/IMAGES/sadguru_three.jpg`,
    copyrightCleared: false,
    identificationNote: "Probably the March 2026 Palacký University MOU. Confirm the event and names before publication.",
  },
  {
    id: "mou-ceremony-3",
    src: web("sadguru_two"),
    alt: "Two participants, one of them a visiting scientist, holding signed agreement documents on stage with Sadguru Sri Madhusudan Sai",
    credit: WATERMARK,
    watermark: WATERMARK,
    sourceFile: `${DOCS}/IMAGES/sadguru_two.jpg`,
    copyrightCleared: false,
    identificationNote: "Probably the March 2026 Palacký University MOU; the scientist may be Prof. Pavel Pospíšil. Confirm before publication.",
  },

  // Research scholar at Palacký University (Imaging and Molecular Biology facility pages)
  {
    id: "scholar-cell-lab",
    src: web("research_scholder_in_lab_with_equipment"),
    alt: "Research scholar seated in a cell culture laboratory beside a biosafety cabinet and inverted microscopes",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/research_scholder_in_lab_with_equipment.jpeg`,
    copyrightCleared: false,
    identificationNote: "Researcher likely Anil Chandra G. V. Confirm before publication.",
  },
  {
    id: "scholar-optics",
    src: web("research_scholer_conducting_an_optics_experiment"),
    alt: "Research scholar working at an optics bench in a laboratory lit with green light",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/research_scholer_conducting_an_optics_experiment.jpeg`,
    copyrightCleared: false,
    identificationNote: "Researcher likely Anil Chandra G. V. Confirm before publication.",
  },
  {
    id: "scholar-palacky",
    src: web("research_scholer_outside_university"),
    alt: "Research scholar standing outside Building F2 of the Faculty of Science, Palacký University Olomouc",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/research_scholer_outside_university.jpeg`,
    copyrightCleared: false,
    identificationNote: "Researcher likely Anil Chandra G. V. Confirm before publication.",
  },
  {
    id: "scholar-andor",
    src: web("research_scholer_working_on_a_computer"),
    alt: "Research scholar at a computer next to an Andor imaging system, with a microscope image on the screen",
    credit: SSASR_PHOTO,
    sourceFile: `${DOCS}/IMAGES/research_scholer_working_on_a_computer.jpeg`,
    copyrightCleared: false,
    identificationNote: "Researcher likely Anil Chandra G. V. Confirm before publication.",
  },

  // Explanatory graphics (AI-generated; check claims before use, Req 13.5)
  {
    id: "upe-infographic",
    src: web("what_are_ultra_weak_photons"),
    alt: "Infographic titled What is Ultraweak Photon Emission, with its definition, origins in reactive oxygen species, and possible biomedical and emerging applications",
    credit: "AI-generated graphic",
    aiGenerated: true,
    sourceFile: `${DOCS}/IMAGES/what_are_ultra_weak_photons.png`,
    copyrightCleared: false,
    copyrightNote:
      "Same file as 2603/about_ultraweak_photon_emission.png. Contains claim terms (early disease detection, non-invasive): needs owner approval under Req 12.",
  },
  {
    id: "methodology-collage",
    src: web("biophoton_research_methadology"),
    alt: "Collage of illustrations of biophoton research: a CCD camera, AI signal analysis, oxidative stress on skin, sprouting seeds under stress and quantum biology",
    credit: "AI-generated graphic",
    aiGenerated: true,
    sourceFile: `${DOCS}/2603/biophoton_research_methadology.png`,
    copyrightCleared: false,
    copyrightNote: "Illustrative only; includes speculative topics (coherent biophotons, biofield). Needs owner approval.",
  },
  {
    id: "biophoton-concept",
    src: web("biophoton_concept"),
    alt: "Diagram titled Biophotons are a universal mechanism for the regulation and transmission of signals in the body, listing six proposed biophotonic mechanisms",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/biophoton_concept.jpg`,
    copyrightCleared: false,
    copyrightNote: "Makes scientific claims that SSASR has not shown (Req 13.5). Do not use without owner approval.",
  },
  {
    id: "quantum-biology",
    src: web("Quantum-effects-in-biological-processes-Exploring-quantum-influences-on-DNA-replication"),
    alt: "Circular diagram titled Quantum Biology, linking quantum processes to photosynthesis, cellular respiration, DNA repair, vision and magnetic compasses",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/Quantum-effects-in-biological-processes-Exploring-quantum-influences-on-DNA-replication.jpg`,
    copyrightCleared: false,
    copyrightNote: "Third-party diagram, not about SSASR research. Do not use without owner approval.",
  },

  // Published research figures (third-party rule, Req 13.4)
  {
    id: "upe-face",
    src: web("false_color_face"),
    alt: "Two false-colour maps of ultra-weak photon emission from a human face, the second divided into numbered measurement regions",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/false_color_face.png`,
    copyrightCleared: false,
  },
  {
    id: "upe-leaf-injury",
    src: web("false_color_leaf"),
    alt: "Three images of a leaf: a white-light reference and two false-colour maps of its ultra-weak photon emission, low before and higher after treatment",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/false_color_leaf.jpg`,
    copyrightCleared: false,
    copyrightNote: "false_color_leaf_2.jpg is the same picture. Possibly the same figure as 2603/5 leaf.jpg already in the app (uncleared).",
  },
  {
    id: "upe-seedlings",
    src: web("flase_color_leaf_3"),
    alt: "False-colour photon emission images of living and dead seedlings, and a red-to-white emission image of three leaves",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/flase_color_leaf_3.jpg`,
    copyrightCleared: false,
  },
  {
    id: "upe-human-upper-body",
    src: web("human_false_color"),
    alt: "Measurement setup and false-colour maps of ultra-weak photon emission from a person's head and upper body, with a bar chart of emission intensity",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/human_false_color.jpg`,
    copyrightCleared: false,
  },
  {
    id: "upe-human-trunk",
    src: web("human_trunk_diffusion_image"),
    alt: "Photon emission images, photographs and body diagrams of measurement sites on the front, back and arm of a person",
    credit: THIRD_PARTY,
    sourceFile: `${DOCS}/2603/human_trunk_diffusion_image.jpg`,
    copyrightCleared: false,
  },

  // Other
  {
    id: "smsimsr-flyer",
    src: web("SMSIMSR"),
    alt: "Information card of the Sai Society for Advanced Scientific Research with the SSASR logo and Prof. G. V. Prabhakara Rao's name, describing its research focus",
    credit: "SSASR",
    sourceFile: `${DOCS}/SMSIMSR.png`,
    copyrightCleared: false,
    copyrightNote:
      "Lists claim terms (non-invasive diagnostic technologies, early detection) and speculative topics. Needs owner approval under Req 12.",
  },
];

export default images;
