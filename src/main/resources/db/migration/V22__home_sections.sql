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
WHERE status = 'F'
  AND summary IN (
    'AI summary generation failed',
    '지원하지 않는 AI 제공자에요',
    '유효하지 않은 AI API 키에요',
    'AI 모델이 제공자에 속하지 않아요',
    'AI 제공자 설정 권한이 잘못됐어요',
    'AI 제공자 서비스를 일시적으로 사용할 수 없어요',
    'AI 제공자 설정을 찾을 수 없어요',
    'AI 모델을 찾을 수 없어요',
    'AI 제공자를 찾을 수 없어요',
    'AI API 키가 설정되지 않았어요',
    'AI 응답의 링크가 요청한 링크와 달라요',
    'AI 응답이 비어 있어요',
    'AI 요약에 필요한 입력이 비어 있어요',
    '종료일은 시작일과 같거나 뒤여야 해요',
    '조회 기간은 최대 366일이에요',
    'AI가 처리할 수 있는 입력 길이를 초과했어요',
    'AI 제공자가 요약 입력을 차단했어요',
    'AI 제공자가 요약 출력을 차단했어요',
    'AI 제공자 공식 HTTPS 주소를 입력해 주세요',
    '모델 식별자를 입력해 주세요',
    '모델 식별자는 최대 100자예요',
    '모델 식별자에는 영문, 숫자, 점, 밑줄, 하이픈만 사용할 수 있어요',
    '모델 우선순위는 1 이상이어야 해요',
    '모델 제한은 1 이상이어야 해요',
    'AI 설정 관리 권한이 없어요',
    'AI 설정을 관리할 사용자를 찾을 수 없어요',
    '관리할 AI 제공자를 찾을 수 없어요',
    '모델을 추가할 제공자를 찾을 수 없어요',
    '관리할 AI 모델을 찾을 수 없어요',
    '프롬프트를 설정할 AI 제공자를 찾을 수 없어요',
    '이미 등록된 AI 업체예요',
    '이 제공자에 이미 등록된 모델이에요',
    '이 제공자의 개인 키가 이미 등록되어 있어요',
    '실행 어댑터가 없는 업체는 활성화할 수 없어요',
    '비활성 AI 제공자는 사용할 수 없어요',
    '비활성 AI 모델은 사용할 수 없어요',
    'AI 제공자 요청 권한이 없어요',
    'AI 제공자가 요청을 거부했어요',
    'AI 제공자에서 요청한 모델을 찾을 수 없어요',
    'AI 제공자 응답 시간이 초과됐어요',
    'AI 제공자에 연결하지 못했어요',
    'AI 제공자 요청이 너무 많아요',
    'AI 제공자 사용 한도를 모두 사용했어요',
    '오늘 쓸 수 있는 AI 정리 횟수를 다 썼어요',
    'AI가 가져올 원문 주소가 올바르지 않아요',
    'AI가 원문을 가져오지 못했어요',
    'AI가 요청한 주소와 다른 원문을 가져왔어요',
    'AI가 읽을 수 없는 원문 형식이에요',
    'AI가 원문 페이지를 찾을 수 없어요',
    '원문 페이지에 로그인이 필요해요',
    '원문 페이지가 AI의 접근을 차단했어요',
    '원문 페이지를 보려면 결제가 필요해요',
    '원문 페이지 접근이 제한됐어요',
    'AI가 요약 요청을 거절했어요',
    'AI가 출력 토큰 한도에 도달했어요',
    'AI가 요약 응답을 끝내지 못했어요',
    'AI 요약 응답의 형식이 올바르지 않아요',
    'AI 응답의 토큰 사용량이 올바르지 않아요',
    'Claude 요약의 출력 토큰 한도를 설정해 주세요',
    '시스템 프롬프트를 입력해 주세요',
    '시스템 프롬프트는 최대 10,000자예요',
    '사용자 프롬프트 틀은 최대 10,000자예요',
    '사용자 프롬프트 틀에 필수 변수가 빠졌어요',
    '사용자 프롬프트 틀에 등록되지 않은 변수가 있어요',
    '변수는 최대 20개까지 둘 수 있어요',
    '변수 이름은 영문자로 시작하는 영문, 숫자, 밑줄 1~50자여야 해요',
    '변수 이름이 겹쳐요',
    '서버 변수 이름은 추가 변수에 쓸 수 없어요',
    '변수 값은 최대 2,000자예요',
    '출력 필드 8개를 한 번씩 입력해 주세요',
    '출력 필드 9개를 한 번씩 입력해 주세요',
    '출력 필드 설명은 최대 2,000자예요',
    '시스템 프롬프트에 등록되지 않은 변수가 있어요',
    '시스템 프롬프트에 서버 변수를 쓸 수 없어요',
    '프롬프트에서 쓰고 있는 공통 변수는 지우거나 이름을 바꿀 수 없어요',
    '프롬프트 설정이 없는 AI 제공자는 사용할 수 없어요'
);
