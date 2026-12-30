export interface NavItem {
  label: string;
  path: string;
  subItems?: NavItem[];
  /** When set, the item is shown as current for this path and every path below it. */
  activePrefix?: string;
}

export interface HeroSlide {
  imageSrc: string;
  alt: string;
  caption?: string;
  headline?: string;
}

export interface Quote {
  text: string;
  attribution: string;
}

export interface PersonRecord {
  name: string;
  designation: string;
  institution?: string;
}

export interface GalleryItem {
  src: string;
  caption: string;
  alt: string;
}

/** A video of the site. It is uploaded to the Media library and found by its key; nothing is loaded from other sites. */
export interface VideoEntry {
  title: string;
  /** Media_Key of the uploaded video (spec ssasr-single-image-and-layout, Requirement 12.8). */
  mediaKey: string;
}

export interface PublicationEntry {
  title: string;
  authors?: string[];
  link?: string;
  type: "patent" | "paper";
}

export interface NewsEntry {
  title: string;
  excerpt: string;
  link?: string;
  date?: string;
}

export interface ContactPerson {
  role: "chairman" | "secretary";
  name: string;
  email?: string;
  phone?: string;
}

export interface RelatedSite {
  label: string;
  url: string;
}

export interface ContactInfo {
  address: string;
  phone: string;
  email: string;
}

export interface FeedbackValues {
  name: string;
  email: string;
  subject: string;
  message: string;
}
