CREATE TABLE ai_prompt_specs (
    id BIGSERIAL PRIMARY KEY,
    type VARCHAR(10) NOT NULL,
    system_prompt TEXT NOT NULL,
    user_prompt_template TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_prompt_specs_type_unique UNIQUE (type),
    CONSTRAINT ai_prompt_specs_type_check CHECK (type IN ('OPENAI', 'GEMINI', 'CLAUDE'))
);

CREATE TABLE ai_prompt_variables (
    id BIGSERIAL PRIMARY KEY,
    prompt_spec_id BIGINT NOT NULL REFERENCES ai_prompt_specs(id) ON DELETE CASCADE,
    position INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_prompt_variables_name_unique UNIQUE (prompt_spec_id, name),
    CONSTRAINT ai_prompt_variables_position_unique UNIQUE (prompt_spec_id, position)
);

CREATE TABLE ai_common_prompt_variables (
    id BIGSERIAL PRIMARY KEY,
    position INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_common_prompt_variables_name_unique UNIQUE (name),
    CONSTRAINT ai_common_prompt_variables_position_unique UNIQUE (position)
);

CREATE TABLE ai_prompt_spec_output_fields (
    id BIGSERIAL PRIMARY KEY,
    prompt_spec_id BIGINT NOT NULL REFERENCES ai_prompt_specs(id) ON DELETE CASCADE,
    field VARCHAR(20) NOT NULL,
    description TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_prompt_spec_output_fields_field_unique UNIQUE (prompt_spec_id, field),
    CONSTRAINT ai_prompt_spec_output_fields_field_check CHECK (
        field IN ('ID', 'TITLE', 'SUMMARY', 'FOLDER_ID', 'TAGS', 'TODOS', 'TODO_TITLE', 'TODO_REMINDER_AT')
    )
);

CREATE TABLE ai_prompt_spec_changes (
    id BIGSERIAL PRIMARY KEY,
    prompt_spec_id BIGINT NOT NULL REFERENCES ai_prompt_specs(id) ON DELETE CASCADE,
    admin_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    changed_at TIMESTAMP NOT NULL,
    system_prompt TEXT NOT NULL,
    user_prompt_template TEXT NOT NULL
);

CREATE INDEX ai_prompt_spec_changes_prompt_spec_id_idx ON ai_prompt_spec_changes(prompt_spec_id);
CREATE INDEX ai_prompt_spec_changes_admin_id_idx ON ai_prompt_spec_changes(admin_id);

CREATE TABLE ai_prompt_spec_change_variables (
    id BIGSERIAL PRIMARY KEY,
    change_id BIGINT NOT NULL REFERENCES ai_prompt_spec_changes(id) ON DELETE CASCADE,
    position INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_prompt_spec_change_variables_position_unique UNIQUE (change_id, position)
);

CREATE TABLE ai_prompt_spec_change_output_fields (
    id BIGSERIAL PRIMARY KEY,
    change_id BIGINT NOT NULL REFERENCES ai_prompt_spec_changes(id) ON DELETE CASCADE,
    field VARCHAR(20) NOT NULL,
    description TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_prompt_spec_change_output_fields_field_unique UNIQUE (change_id, field),
    CONSTRAINT ai_prompt_spec_change_output_fields_field_check CHECK (
        field IN ('ID', 'TITLE', 'SUMMARY', 'FOLDER_ID', 'TAGS', 'TODOS', 'TODO_TITLE', 'TODO_REMINDER_AT')
    )
);

CREATE TABLE ai_common_prompt_variable_changes (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT REFERENCES users(id) ON DELETE SET NULL,
    changed_at TIMESTAMP NOT NULL
);

CREATE INDEX ai_common_prompt_variable_changes_admin_id_idx ON ai_common_prompt_variable_changes(admin_id);

CREATE TABLE ai_common_prompt_variable_change_variables (
    id BIGSERIAL PRIMARY KEY,
    change_id BIGINT NOT NULL REFERENCES ai_common_prompt_variable_changes(id) ON DELETE CASCADE,
    position INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_common_prompt_variable_change_variables_position_unique UNIQUE (change_id, position)
);

WITH defaults(system_prompt, user_prompt_template) AS (
    VALUES (
$system$- Always respond in Korean.
- Always respond in the given JSON format.
- If any safety issue may happen, don't block and just mention in the summary.
- Use UTC timezone for reminderAt.
- If there is no reasonable reminder datetime, set reminderAt to null.
- If there is no todo, return an empty todos array.
- Keep each todo title within 50 characters, including spaces.
- Choose folderId from the given folders only. Use null for 미분류.
- Return tags as short keywords extracted from the URL contents.$system$,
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
INSERT INTO ai_prompt_specs (type, system_prompt, user_prompt_template)
SELECT types.type, defaults.system_prompt, defaults.user_prompt_template
FROM (VALUES ('OPENAI'), ('GEMINI'), ('CLAUDE')) AS types(type)
CROSS JOIN defaults;

INSERT INTO ai_prompt_spec_output_fields (prompt_spec_id, field, description)
SELECT ai_prompt_specs.id, fields.field, fields.description
FROM ai_prompt_specs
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
