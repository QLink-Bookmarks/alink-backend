SET
search_path TO qlink_local, public;

TRUNCATE TABLE users, folders, ai_providers, available_models, user_providers,
    prompt_specs, prompt_variables, prompt_spec_output_fields,
    prompt_specs_history, prompt_variables_history, prompt_spec_output_fields_history
RESTART IDENTITY CASCADE;

-- Users
INSERT INTO users (
    id,
    username,
    nickname,
    role,
    avatar_url,
    avatar_emoji,
    theme,
    accent,
    allows_reminder,
    default_ai_provider_id,
    default_model_id,
    created_at,
    updated_at
)
VALUES (
    1,
    'dev-admin',
    '개발용 관리자',
    'SUPER_ADMIN',
    null,
    null,
    'L',
    'G',
    true,
    null,
    null,
    '2026-05-16T23:55:55Z',
    '2026-05-16T23:55:55Z'
);

-- Folders
INSERT INTO folders (id, owner_id, name, emoji, shared_at, created_at, updated_at)
VALUES (1, 1, '개발용 폴더', '👨🏻‍💻', null, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z');

-- AI Providers
INSERT INTO ai_providers (id, type, base_url, created_at, updated_at)
VALUES
    (1, 'GEMINI', 'https://generativelanguage.googleapis.com/v1beta', '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (2, 'OPENAI', 'https://api.openai.com/v1', '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z');

WITH defaults(type, content) AS (
    VALUES (
        'SYSTEM',
$system$- Always respond in Korean.
- Always respond in the given JSON format.
- If any safety issue may happen, don't block and just mention in the summary.
- Use UTC timezone for reminderAt.
- If there is no reasonable reminder datetime, set reminderAt to null.
- If there is no todo, return an empty todos array.
- Keep each todo title within 50 characters, including spaces.
- Choose folderId from the given folders only. Use null for 미분류.
- Return tags as short keywords extracted from the URL contents.$system$
    ), (
        'USER',
$user$    ## Instruction
    - Understand the contents in the URL given below by the user as a bookmark.
    - Paraphrase, summarize the contents in one line. Mention the deadline/state if included in the content.
    - {{titleInstruction}}
    - {{todoInstruction}}
    - {{folderInstruction}}

    ## Link ID
    - {{linkId}}

    ## URL
    - {{url}}

    {{titleSection}}
    {{folderSection}}$user$
    )
)
INSERT INTO prompt_specs (provider_id, type, content)
SELECT ai_providers.id, defaults.type, defaults.content
FROM ai_providers
CROSS JOIN defaults;

INSERT INTO prompt_spec_output_fields (provider_id, field, description)
SELECT ai_providers.id, fields.field, fields.description
FROM ai_providers
CROSS JOIN (
    VALUES
        ('ID', 'link id given in the prompt'),
        ('TITLE', 'title of the url contents'),
        ('SUMMARY', 'one-liner-summary of the url contents for the user who wants to see important information quickly'),
        ('FOLDER_ID', 'folder id selected from the folders given in the prompt. Use null for 미분류.'),
        ('TAGS', 'short keywords extracted from the URL contents'),
        ('TODOS', 'reasonable tasks which the user should do if the URL content includes any task or deadline'),
        ('TODO_TITLE', 'title of the todo within 50 characters, including spaces'),
        ('TODO_REMINDER_AT', 'todo reminder datetime in UTC timezone. Use null if no reasonable reminder datetime exists.')
) AS fields(field, description);

-- Available Models
INSERT INTO available_models (id, provider_id, model, priority, rpd_limit, tpd_limit, created_at, updated_at)
VALUES
    (1, 1, 'gemini-3.5-flash', 1, 20, null, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (2, 1, 'gemini-3-flash-preview', 2, 20, null, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (3, 1, 'gemini-3.1-flash-lite', 3, 500, null, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (4, 2, 'gpt-5.5', 1, 20, 2000000, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (5, 2, 'gpt-5.4', 2, 20, 2000000, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (6, 2, 'gpt-5.4-mini', 3, 500, 50000000, '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z');

-- User Providers
INSERT INTO user_providers (id, user_id, provider_id, user_role, api_key, created_at, updated_at)
VALUES
    (1, 1, 1, 'SUPER_ADMIN', 'v1:W7+F1lcrEb0xVfYD:Uvy5FM1Wvd3xte0Aurm3+8aB9n/l/kiC5qOH2F47mLIjHSzkkPRWIkM1+rBjqusplSvRameNvQ==', '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z'),
    (2, 1, 2, 'SUPER_ADMIN', 'v1:jwJzx4sq513gGlpP:1VqGQ5gHbjUI7vHZFyf+jsVdeN+QA9MTi+4IzMiQQ/gMJTUargBHiTCj5i+Md27XDsfyvMfO34X1CyrcdkXiVBkE0NvHD+7t7XBfwi5FkCrQOJyY7QkyedqYEnCSYRcQvjcbZdFZvV8MFZ5W/op6fFhAuFkR5GEctknn2T66XNjong+QexqPVKqv6EuQbIs5FPFHGLVAi2b/w2zn5rJU3BQVB3gLt5PqYtF1lt8lI8Zbzmzn', '2026-05-16T23:55:55Z', '2026-05-16T23:55:55Z');
