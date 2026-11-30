-- Modifications for the Surfer / Provider / Admin portal rework.
-- Existing columns are kept; new ones are added. Enum-like columns are VARCHAR, so new values
-- (COMMUNITY_ADMIN role, BLOCKED status, KIDS/SURF_CAMP lesson types, ALL_LEVELS, ...) need no DDL.

-- ---------- users ----------
ALTER TABLE users
    ADD COLUMN country VARCHAR(100),
    ADD COLUMN profile_picture_url VARCHAR(500),
    ADD COLUMN status_reason VARCHAR(1000),
    ADD COLUMN last_login_at TIMESTAMPTZ,
    ADD COLUMN deleted_at TIMESTAMPTZ;
UPDATE users SET country = nationality WHERE country IS NULL;
CREATE INDEX idx_users_created_at ON users (created_at);

-- ---------- surfer profiles ----------
ALTER TABLE surfer_profiles
    ADD COLUMN surfing_experience VARCHAR(50),
    ADD COLUMN emergency_contact_name VARCHAR(150),
    ADD COLUMN emergency_contact_number VARCHAR(30),
    ADD COLUMN emergency_contact_relationship VARCHAR(50);

CREATE TABLE skill_progress (
    id BIGSERIAL PRIMARY KEY,
    surfer_user_id BIGINT NOT NULL REFERENCES users(id),
    skill_level VARCHAR(20) NOT NULL,
    progress_percent INTEGER NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    note VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_skill_progress_surfer ON skill_progress (surfer_user_id, recorded_at);

-- ---------- surf locations ----------
ALTER TABLE surf_locations
    ADD COLUMN area VARCHAR(100),
    ADD COLUMN best_season VARCHAR(100),
    ADD COLUMN wave_type VARCHAR(30),
    ADD COLUMN image_url VARCHAR(500);
ALTER TABLE surf_locations ADD CONSTRAINT uq_surf_locations_name UNIQUE (name);

CREATE TABLE surf_location_skill_levels (
    surf_location_id BIGINT NOT NULL REFERENCES surf_locations(id) ON DELETE CASCADE,
    skill_level VARCHAR(20) NOT NULL
);
CREATE INDEX idx_surf_location_skill_levels_location ON surf_location_skill_levels (surf_location_id);

-- ---------- schools ----------
ALTER TABLE surf_schools
    ADD COLUMN contact_person_name VARCHAR(150),
    ADD COLUMN instagram_url VARCHAR(255),
    ADD COLUMN facebook_url VARCHAR(255),
    ADD COLUMN website_url VARCHAR(255),
    ADD COLUMN opening_time TIME,
    ADD COLUMN closing_time TIME,
    ADD COLUMN category VARCHAR(30),
    ADD COLUMN region VARCHAR(100),
    ADD COLUMN cover_image_url VARCHAR(500),
    ADD COLUMN deleted_at TIMESTAMPTZ;
UPDATE surf_schools SET category = 'SURF_SCHOOL' WHERE category IS NULL;

CREATE TABLE school_activity_logs (
    id BIGSERIAL PRIMARY KEY,
    school_id BIGINT NOT NULL REFERENCES surf_schools(id),
    action VARCHAR(20) NOT NULL,
    performed_by_user_id BIGINT REFERENCES users(id),
    note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_school_activity_logs_school ON school_activity_logs (school_id, created_at);

-- ---------- instructors ----------
ALTER TABLE instructors
    ADD COLUMN phone VARCHAR(30),
    ADD COLUMN email VARCHAR(100),
    ADD COLUMN status VARCHAR(20);
UPDATE instructors SET status = CASE WHEN active THEN 'ACTIVE' ELSE 'INACTIVE' END;
ALTER TABLE instructors ALTER COLUMN status SET NOT NULL;
CREATE INDEX idx_instructors_status ON instructors (status);

-- ---------- lessons ----------
ALTER TABLE lessons ADD COLUMN image_url VARCHAR(500);

-- ---------- slots ----------
CREATE INDEX idx_slots_start_time ON lesson_slots (start_time);

-- ---------- equipment ----------
ALTER TABLE equipment
    ADD COLUMN available_quantity INTEGER,
    ADD COLUMN condition VARCHAR(50),
    ADD COLUMN description VARCHAR(2000),
    ADD COLUMN image_url VARCHAR(500),
    ADD COLUMN status VARCHAR(20);
UPDATE equipment SET available_quantity = total_quantity,
                     status = CASE WHEN available THEN 'AVAILABLE' ELSE 'MAINTENANCE' END;
ALTER TABLE equipment ALTER COLUMN available_quantity SET NOT NULL;
ALTER TABLE equipment ALTER COLUMN status SET NOT NULL;
ALTER TABLE equipment ALTER COLUMN rental_price_per_hour DROP NOT NULL;
ALTER TABLE equipment ALTER COLUMN rental_price_per_day DROP NOT NULL;
CREATE INDEX idx_equipment_status ON equipment (status);

-- ---------- bookings ----------
ALTER TABLE bookings
    ADD COLUMN booking_ref VARCHAR(20),
    ADD COLUMN cancellation_reason VARCHAR(1000),
    ADD COLUMN cancelled_at TIMESTAMPTZ;
UPDATE bookings SET booking_ref = 'BK-' || lpad(id::text, 4, '0') WHERE booking_ref IS NULL;
-- booking_ref is assigned right after insert (BK-<zero-padded id>) in the same transaction.
ALTER TABLE bookings ADD CONSTRAINT uq_bookings_ref UNIQUE (booking_ref);
CREATE INDEX idx_bookings_created_at ON bookings (created_at);

-- ---------- reviews ----------
CREATE TABLE reviews (
    id BIGSERIAL PRIMARY KEY,
    booking_id BIGINT NOT NULL UNIQUE REFERENCES bookings(id),
    surfer_user_id BIGINT NOT NULL REFERENCES users(id),
    school_id BIGINT NOT NULL REFERENCES surf_schools(id),
    lesson_id BIGINT REFERENCES lessons(id),
    instructor_id BIGINT REFERENCES instructors(id),
    rating INTEGER NOT NULL CHECK (rating BETWEEN 1 AND 5),
    comment VARCHAR(2000),
    hidden BOOLEAN NOT NULL DEFAULT false,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_reviews_school ON reviews (school_id);
CREATE INDEX idx_reviews_surfer ON reviews (surfer_user_id);
CREATE INDEX idx_reviews_lesson ON reviews (lesson_id);

-- ---------- reports ----------
CREATE TABLE reports (
    id BIGSERIAL PRIMARY KEY,
    reporter_user_id BIGINT REFERENCES users(id),
    target_type VARCHAR(20) NOT NULL,
    target_id BIGINT NOT NULL,
    reason VARCHAR(2000) NOT NULL,
    status VARCHAR(20) NOT NULL,
    resolution_note VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_reports_status ON reports (status);

-- ---------- surf conditions cache ----------
CREATE TABLE surf_condition_snapshots (
    id BIGSERIAL PRIMARY KEY,
    surf_location_id BIGINT NOT NULL REFERENCES surf_locations(id),
    forecast_date DATE NOT NULL,
    wave_height_m DOUBLE PRECISION,
    wave_period_s DOUBLE PRECISION,
    wind_speed_kmh DOUBLE PRECISION,
    wind_direction VARCHAR(10),
    temperature_c DOUBLE PRECISION,
    weather_code INTEGER,
    weather_summary VARCHAR(100),
    tide VARCHAR(30),
    rating VARCHAR(20),
    source VARCHAR(20) NOT NULL,
    recorded_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_condition_snapshot UNIQUE (surf_location_id, forecast_date)
);

-- ---------- achievements ----------
CREATE TABLE achievements (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(40) NOT NULL UNIQUE,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(500),
    icon VARCHAR(50),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
INSERT INTO achievements (code, title, description, icon) VALUES
('FIRST_LESSON', 'First Lesson', 'Completed your first surf lesson', 'waves'),
('WAVE_RIDER', 'Wave Rider', 'Completed 5 surf lessons', 'trophy'),
('CONSISTENT_SURFER', 'Consistent Surfer', 'Surfed 3 weeks in a row or 4+ lessons in a month', 'calendar-check'),
('PROGRESS_STAR', 'Progress Star', 'Moved up a skill level', 'star');

CREATE TABLE surfer_achievements (
    id BIGSERIAL PRIMARY KEY,
    surfer_user_id BIGINT NOT NULL REFERENCES users(id),
    achievement_id BIGINT NOT NULL REFERENCES achievements(id),
    earned_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_surfer_achievement UNIQUE (surfer_user_id, achievement_id)
);

-- ---------- generic activity log ----------
CREATE TABLE activity_logs (
    id BIGSERIAL PRIMARY KEY,
    actor_user_id BIGINT REFERENCES users(id),
    role VARCHAR(30),
    school_id BIGINT REFERENCES surf_schools(id),
    surfer_user_id BIGINT REFERENCES users(id),
    type VARCHAR(40) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    entity_type VARCHAR(40),
    entity_id BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_activity_logs_school ON activity_logs (school_id, created_at);
CREATE INDEX idx_activity_logs_surfer ON activity_logs (surfer_user_id, created_at);
