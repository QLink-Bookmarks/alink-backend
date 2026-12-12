CREATE TABLE prompt_specs (
    id BIGSERIAL PRIMARY KEY,
    provider_id BIGINT,
    type VARCHAR(10) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE prompt_variables (
    id BIGSERIAL PRIMARY KEY,
    provider_id BIGINT,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT prompt_variables_provider_name_unique UNIQUE (provider_id, name)
);

CREATE TABLE prompt_spec_output_fields (
    id BIGSERIAL PRIMARY KEY,
    provider_id BIGINT NOT NULL,
    field VARCHAR(20) NOT NULL,
    description TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT prompt_spec_output_fields_provider_field_unique UNIQUE (provider_id, field)
);

CREATE TABLE prompt_specs_history (
    history_id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT,
    id BIGINT NOT NULL,
    provider_id BIGINT,
    type VARCHAR(10) NOT NULL,
    content TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE prompt_variables_history (
    history_id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT,
    id BIGINT NOT NULL,
    provider_id BIGINT,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

CREATE TABLE prompt_spec_output_fields_history (
    history_id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT,
    id BIGINT NOT NULL,
    provider_id BIGINT NOT NULL,
    field VARCHAR(20) NOT NULL,
    description TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now()
);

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
