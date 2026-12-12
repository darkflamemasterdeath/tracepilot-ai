ALTER TABLE obs_error_event ADD COLUMN IF NOT EXISTS resolved_frames text;
ALTER TABLE obs_error_event ADD COLUMN IF NOT EXISTS user_identifier VARCHAR(128);
