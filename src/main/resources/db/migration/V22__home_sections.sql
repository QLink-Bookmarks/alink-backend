-- 기본 진입 화면 (#287)
ALTER TABLE users
ADD COLUMN entry_screen VARCHAR(1) NOT NULL DEFAULT 'H',
ADD CONSTRAINT users_entry_screen_check CHECK (entry_screen IN ('H', 'L'));

-- 열람 기록과 잊고 있던 링크 제외 (#290)
CREATE TABLE link_views (
    id BIGSERIAL PRIMARY KEY,
    link_id BIGINT NOT NULL REFERENCES links(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    viewed_at TIMESTAMP NOT NULL
);

CREATE INDEX link_views_user_id_viewed_at_link_id_idx ON link_views (user_id, viewed_at, link_id);
CREATE INDEX link_views_link_id_user_id_viewed_at_idx ON link_views (link_id, user_id, viewed_at);

ALTER TABLE links
ADD COLUMN forgotten_excluded_at TIMESTAMP;

ALTER TABLE users
ADD COLUMN is_forgotten_exclusion_confirm_skipped BOOLEAN NOT NULL DEFAULT FALSE;

-- AI 정리 실패 사유와 실패한 시도 (#289)
ALTER TABLE ai_jobs
    ADD COLUMN reason VARCHAR(30),
    ADD COLUMN reason_detail VARCHAR(40),
    ADD CONSTRAINT ai_jobs_reason_check CHECK (reason IN (
        'SOURCE_UNREADABLE', 'SOURCE_RESTRICTED', 'CONTENT_BLOCKED', 'APP_DAILY_LIMIT', 'APP_MODEL_UNAVAILABLE',
        'REQUEST_REJECTED', 'PROVIDER_UNAVAILABLE', 'RESPONSE_INVALID', 'UNKNOWN'
    )),
    ADD CONSTRAINT ai_jobs_reason_detail_check CHECK (reason_detail IN (
        'SOURCE_URL_INVALID', 'SOURCE_FETCH_FAILED', 'SOURCE_UNSUPPORTED_TYPE', 'SOURCE_TOO_LARGE', 'SOURCE_NOT_FOUND',
        'SOURCE_LOGIN_REQUIRED', 'SOURCE_BOT_BLOCKED', 'SOURCE_PAYWALL', 'SOURCE_RESTRICTED_OTHER',
        'PROMPT_BLOCKED', 'OUTPUT_BLOCKED', 'REFUSED', 'APP_DAILY_LIMIT_REACHED', 'MODEL_INACTIVE', 'APP_CONFIG_MISSING',
        'PROVIDER_AUTH_FAILED', 'PROVIDER_PERMISSION_DENIED', 'PROVIDER_QUOTA_EXHAUSTED', 'PROVIDER_RATE_LIMITED',
        'PROVIDER_MODEL_NOT_FOUND', 'PROVIDER_REQUEST_REJECTED', 'PROVIDER_SERVER_ERROR', 'PROVIDER_TIMEOUT',
        'PROVIDER_CONNECTION_FAILED', 'RESPONSE_INCOMPLETE', 'RESPONSE_OUTPUT_LIMIT', 'RESPONSE_EMPTY',
        'RESPONSE_MALFORMED', 'RESPONSE_USAGE_INVALID', 'RESPONSE_LINK_MISMATCH',
        'JOB_EXPIRED', 'JOB_CONTEXT_LOST', 'SAVE_FAILED', 'UNCLASSIFIED'
    )),
    ADD CONSTRAINT ai_jobs_failure_reason_pair_check CHECK ((reason IS NULL) = (reason_detail IS NULL));

CREATE TABLE ai_job_failures (
    id BIGSERIAL PRIMARY KEY,
    ai_job_id BIGINT NOT NULL REFERENCES ai_jobs(id) ON DELETE CASCADE,
    model_id BIGINT NOT NULL REFERENCES available_models(id) ON DELETE RESTRICT,
    round INT NOT NULL,
    reason_detail VARCHAR(40) NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_job_failures_round_check CHECK (round BETWEEN 1 AND 5),
    CONSTRAINT ai_job_failures_reason_detail_check CHECK (reason_detail IN (
        'SOURCE_URL_INVALID', 'SOURCE_FETCH_FAILED', 'SOURCE_UNSUPPORTED_TYPE', 'SOURCE_TOO_LARGE', 'SOURCE_NOT_FOUND',
        'SOURCE_LOGIN_REQUIRED', 'SOURCE_BOT_BLOCKED', 'SOURCE_PAYWALL', 'SOURCE_RESTRICTED_OTHER',
        'PROMPT_BLOCKED', 'OUTPUT_BLOCKED', 'REFUSED', 'APP_DAILY_LIMIT_REACHED', 'MODEL_INACTIVE', 'APP_CONFIG_MISSING',
        'PROVIDER_AUTH_FAILED', 'PROVIDER_PERMISSION_DENIED', 'PROVIDER_QUOTA_EXHAUSTED', 'PROVIDER_RATE_LIMITED',
        'PROVIDER_MODEL_NOT_FOUND', 'PROVIDER_REQUEST_REJECTED', 'PROVIDER_SERVER_ERROR', 'PROVIDER_TIMEOUT',
        'PROVIDER_CONNECTION_FAILED', 'RESPONSE_INCOMPLETE', 'RESPONSE_OUTPUT_LIMIT', 'RESPONSE_EMPTY',
        'RESPONSE_MALFORMED', 'RESPONSE_USAGE_INVALID', 'RESPONSE_LINK_MISMATCH',
        'JOB_EXPIRED', 'JOB_CONTEXT_LOST', 'SAVE_FAILED', 'UNCLASSIFIED'
    ))
);

CREATE INDEX ai_job_failures_ai_job_id_idx ON ai_job_failures(ai_job_id);
CREATE INDEX ai_job_failures_model_id_idx ON ai_job_failures(model_id);

-- 출력 필드 SOURCE_ACCESS 설명 (#289)
INSERT INTO prompt_spec_output_fields (provider_id, field, description)
SELECT ai_providers.id, fields.field, fields.description
FROM ai_providers
CROSS JOIN (
    VALUES
        ('SOURCE_ACCESS', 'access state of the URL contents. OK if you read the contents. LOGIN_REQUIRED if a login is required, BOT_BLOCKED if the page blocks automated access, PAYWALL if a paywall hides the contents, NOT_FOUND if the page does not exist, UNAVAILABLE if the page could not be opened, UNSUPPORTED_CONTENT if the page has no readable text. If not OK, do not guess the contents.')
) AS fields(field, description);

-- 링크의 마지막 반영 작업 (#289)
ALTER TABLE links
    ADD COLUMN last_ai_job_id BIGINT REFERENCES ai_jobs(id) ON DELETE SET NULL;

CREATE INDEX links_last_ai_job_id_idx ON links (last_ai_job_id);

UPDATE links
SET last_ai_job_id = latest_jobs.job_id
FROM (
    SELECT link_id, MAX(id) AS job_id
    FROM ai_jobs
    GROUP BY link_id
) AS latest_jobs
WHERE links.id = latest_jobs.link_id;

-- 옛 AI 정리 실패 문구 비우기 (#289)
UPDATE links
SET summary = NULL,
    search_text = CONCAT(title, ' ', url, ' ', ARRAY_TO_STRING(tags, ' '), '  ', COALESCE(memo, ''))
WHERE status = 'F';
