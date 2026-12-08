-- V23: MEDIA-1 protected private object key for listening audio in question_groups
ALTER TABLE question_groups ADD COLUMN IF NOT EXISTS audio_object_key VARCHAR(500);
