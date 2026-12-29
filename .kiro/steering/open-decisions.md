# Open Owner Decisions: Check With the Owner Again

> Moved from `ssasr-unified/.kiro/steering` on 2026-12-29 with the website (`ssasr-backend/web`, copied from `ssasr-unified` `36aaa3b`). Paths are relative to `ssasr-backend`. The specs it names stay in `../ssasr/ssasr-unified/.kiro/specs/` as reference.

The owner has not yet answered the decisions below (asked on the `ssasr-content-gaps` spec). **At the start of any session on this project, remind the owner that these are open and ask whether he has decided.** Until he decides, keep the current site text and do not do the tasks that depend on them. When he answers, record the answer in the table, apply it to the files listed, and remove the item from this file once the change is done.

Spec: `../ssasr/ssasr-unified/.kiro/specs/ssasr-content-gaps/requirements.md`, section "Owner Decisions Needed". The source for Q1 to Q7 is `ssasr/project_docs/GVP-Observation on the site-12.4.26 6.30pm.docx` (owner review, 12 April 2026).

| # | Question | Answer | Spec section |
|---|---|---|---|
| Q1 | Lab name: "BPE Lab — Biophoton Electrophysiology Laboratory" or "BPR Lab – Biophoton Research Laboratory"? Does the main-app "BPE Lab Setup" page change too? | open | Requirement 1.7 |
| Q2 | Lab build cost: ₹30,000 (Report V2 says "INR 30k") or ₹30 lakh (GVP review, "Need to check the figures")? | open | Requirement 1.7 |
| Q3 | Dark box temperature: -23.5°C or -30°C? (The main-app text from ssasr.org also says the PMT is cooled to -28°C; that may be a different part.) | open | Requirement 1.7 |
| Q4 | Rename the "Fund Research" section to "Support Research"? Keep the URLs `/biophoton/fund-research/...`, or move them to `/biophoton/support-research/...` with redirects? | open | Requirement 2.1, 2.2, 16.4 |
| Q5 | Remove the funding tiers (₹1 lakh to ₹50 lakh+) and the "illustrative" note, and invite support "in kind or cash or collaboration" instead? | open | Requirement 2.4 |
| Q6 | Founding wording: "established in September 2014 by Bhagawan Sri Sathya Sai Baba, now operating under the guidance of Sadguru Sri Madhusudan Sai"? | open | Requirement 1.1 |
| Q7 | Research pillar order: UPE first, or keep Biophotonics first (the owner said either is acceptable)? | open | Requirement 1.3 |
| Q8 | Photos with a `saiprakashana.org` watermark: who owns them, and may SSASR publish them? | open | Requirement 13.2 |
| Q9 | Your review asked "Why SSASR Website Upgrade is here?" under Featured Research, but the code has no such text. What did you see, and on which page? | open | Requirement 1.6 |
| Q10 | The "People Behind the Research" section makes the BioPhoton home page (`/biophoton`) taller. It is already over its height budget (F-006 in `../ssasr/ssasr-unified/.kiro/specs/ssasr-fixes/requirements.md`). Accept the extra height, or leave the section off? | open | Requirement 5.5, design decision A9 |
| Q11 | Three pages no longer fit one screen at 1920x1080, so they were reclassified from one-screen (Compact) to longer (Extended) pages in `web/scripts/layout-inventory.json`: Equipment (`/biophoton/fund-research/equipment`, 16 instruments), Research Collaboration and Funding Inquiry (`/biophoton/contact/...`, 10-field enquiry forms). Keep that, or make them compact, for example with the equipment as a list, or shorter forms? | open | Requirements 4.2, 16; design "Changes Made During Implementation" |
| Q12 | The funding programme "Plant Stress Diagnostics" (`web/src/pages/biophoton/FundResearchFundingOpportunities.tsx`) uses "diagnostic", which is on the claim list. Its name is set by the BioPhoton spec (Requirement 16.1). Keep it, or rename it, for example to "Plant Stress Research"? It is allow-listed for now in `web/src/__tests__/claims.allowList.ts`. | open | Requirement 12.3 |
| Q13 | The image shown as the 2025 paper's graphical abstract is really an "SSASR Website Upgrade" infographic (F-008 in `../ssasr/ssasr-unified/.kiro/specs/ssasr-fixes/requirements.md`). Hide it, replace it with the real abstract, or relabel it? This is probably what Q9 is about. | open | F-008 |

## Where each decision applies

Line numbers are from the code as of the spec date. Search for the text if they have moved.

**Q1 (lab name):**
- BioPhoton:
  - `web/src/data/biophoton/facilities.ts` lines 5 to 26
  - `web/src/data/biophoton/homeContent.ts:36`
  - `web/src/data/biophoton/researchAreas.ts:53`
  - `web/src/data/biophoton/researchers.ts:104`
  - `web/src/pages/biophoton/` files: `FacilityUPE.tsx:7`, `BiophotonHomePage.tsx:68`, `AboutSSASRHistory.tsx:15`, `CollaborateAcademic.tsx:11`, `CollaborateTechnology.tsx:25`, `ImpactResearchImpact.tsx:9`, `TechnologyBiophotonics.tsx:24`, `TranslationPrototypes.tsx:18`
- Main app (mirrors ssasr.org, ask before changing):
  - `web/src/data/navigation.ts:30`
  - `web/src/data/labPages.ts` lines 59 to 105
  - `web/src/data/gallery.ts:64`
  - `web/src/pages/BiophotonLabSetupPage.tsx:15`
- Logs: `../ssasr/ssasr-unified/.kiro/specs/ssasr-fixes/requirements.md` F-002 (title text) and `web/scripts/layout-inventory.json` (`backButtonWrap` entry for `upe-facility`).

**Q2 (cost):**
- `web/src/data/biophoton/facilities.ts:8`
- `web/src/data/biophoton/researchAreas.ts:53`
- `web/src/pages/biophoton/CollaborateTechnology.tsx:25`
- `web/src/pages/biophoton/FacilityUPE.tsx:26`

**Q3 (temperature):**
- `web/src/data/biophoton/facilities.ts` lines 8 and 12
- `web/src/data/biophoton/equipment.ts` (`dark-boxes` entry)
- Main app, for reference only: `web/src/data/research.ts:48` (PMT cooled to -28°C)
- `web/src/pages/biophoton/TechnologyBiophotonics.tsx:7`

**Q4 (section label and URLs):**
- `web/src/data/biophoton/navigation.ts` lines 95 to 101
- `web/src/data/biophoton/homeContent.ts:10`
- `web/src/pages/biophoton/BiophotonHomePage.tsx:284`
- `web/src/pages/biophoton/FundResearch*.tsx` (5 files)
- `web/src/pages/biophoton/ContactFundingInquiry.tsx`
- Every link to `/biophoton/fund-research/...`

**Q5 (funding tiers):**
- `web/src/data/biophoton/homeContent.ts` lines 25 to 32 (`fundingTiers`, `fundingTiersNote`)
- `web/src/pages/biophoton/BiophotonHomePage.tsx` lines 60, 61, 281 and 293
- `web/src/pages/biophoton/FundResearchFundingOpportunities.tsx` lines 39 and 51
- `web/src/pages/biophoton/ContactFundingInquiry.tsx:16`

**Q6 (founding wording):**
- `web/src/data/biophoton/homeContent.ts:55`
- `web/src/pages/biophoton/AboutSSASRHistory.tsx:13`
- `web/src/pages/biophoton/AboutSSASRAbout.tsx:21`
- Main app: `web/src/data/home.ts:7` (ssasr.org text, ask before changing)

**Q7 (pillar order):** `web/src/data/biophoton/researchAreas.ts` (array order, lines 6 and 17).

**Q8 (watermarked photos):**
- Source files in `ssasr/project_docs/product_description/SSASR webpage updates/IMAGES/`:
  - `all_faculty_research_scholers_in_class_room.jpg`
  - `dr_gvp_dr_pavel_in_lab.jpg`
  - `dr_pavel_students_presentation.jpg`
  - `sad_guru_one.jpg`, `sadguru_two.jpg`, `sadguru_three.jpg`
- In the app, these go in the image catalogue (`web/src/data/biophoton/images.ts`, created by the `ssasr-content-gaps` tasks) with `copyrightCleared: false`.
- `saiprakashana.org` is already listed in `web/src/data/relatedSites.ts:5`, so the owner may be able to clear these photos easily.

## Content the owner still has to supply

These are not decisions, but the tasks below are blocked until the content arrives. Ask for it at the same time.

- The UPE Facility page text (Requirement 1.8: "The entire page need correction").
- The vision image "generated by Anil" (Requirement 1.2).
- Approval of the Chairman's Message and "Science With a Purpose" text (Requirement 9).
- Each project's status (Requirement 3.4).
- The `demonstrated`, `limitation` and `nextStep` text for the 2025 paper (Requirement 6.3). The Featured Research page already showed wording for these from earlier work. It is now in `web/src/data/biophoton/publications.ts` (`evidence`) unchanged. Ask the owner to confirm or replace it.
- The UPE photon-range figure (Requirement 8.4).
- The PhD student count (Requirement 9.4).
- Privacy, Terms and Accessibility text (Requirement 14).
- The research team's review and approval before deployment (Requirement 1.9).
