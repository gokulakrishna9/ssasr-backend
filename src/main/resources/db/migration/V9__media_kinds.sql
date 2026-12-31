-- Videos and documents in the media library (layout spec, Requirements 12 and 13). Every existing row is an image.
-- size_bytes grows to BIGINT for videos of up to 200 MB and more. A Video's title is the counterpart of an image's
-- alt text; its poster is an image of the library. media_key lets the built-in pages find a file (for example the
-- lab tour video, key "lab-tour"); an ADMIN sets it, and it is unique.
ALTER TABLE media
  ADD COLUMN kind ENUM('IMAGE','VIDEO','DOCUMENT') NOT NULL DEFAULT 'IMAGE' AFTER content_type,
  MODIFY size_bytes BIGINT NOT NULL,
  ADD COLUMN title VARCHAR(200) NULL,
  ADD COLUMN description VARCHAR(1000) NULL,
  ADD COLUMN poster_media_id BIGINT NULL,
  ADD COLUMN media_key VARCHAR(60) NULL,
  ADD UNIQUE KEY uk_media_key (media_key),
  ADD CONSTRAINT fk_media_poster FOREIGN KEY (poster_media_id) REFERENCES media(id) ON DELETE SET NULL;
