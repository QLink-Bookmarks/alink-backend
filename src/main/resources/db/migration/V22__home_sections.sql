-- 기본 진입 화면 (#287)
ALTER TABLE users
ADD COLUMN entry_screen VARCHAR(1) NOT NULL DEFAULT 'H',
ADD CONSTRAINT users_entry_screen_check CHECK (entry_screen IN ('H', 'L'));
