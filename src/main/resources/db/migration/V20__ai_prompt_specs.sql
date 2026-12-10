CREATE TABLE ai_prompt_specs (
    id BIGSERIAL PRIMARY KEY,
    type VARCHAR(10) NOT NULL,
    system_prompt TEXT NOT NULL,
    user_prompt_template TEXT NOT NULL,
    output_schema TEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_prompt_specs_type_unique UNIQUE (type),
    CONSTRAINT ai_prompt_specs_type_check CHECK (type IN ('OPENAI', 'GEMINI', 'CLAUDE'))
);

CREATE TABLE ai_prompt_variables (
    prompt_spec_id BIGINT NOT NULL REFERENCES ai_prompt_specs(id) ON DELETE CASCADE,
    position INT NOT NULL,
    name VARCHAR(50) NOT NULL,
    value TEXT NOT NULL,
    PRIMARY KEY (prompt_spec_id, position),
    CONSTRAINT ai_prompt_variables_name_unique UNIQUE (prompt_spec_id, name)
);

CREATE TABLE ai_common_prompt_variables (
    id BIGINT PRIMARY KEY,
    variables TEXT NOT NULL,
    updated_at TIMESTAMP NOT NULL DEFAULT now(),
    CONSTRAINT ai_common_prompt_variables_singleton CHECK (id = 1)
);

CREATE TABLE ai_prompt_changes (
    id BIGSERIAL PRIMARY KEY,
    admin_id BIGINT NOT NULL,
    changed_at TIMESTAMP NOT NULL,
    prompt_spec_id BIGINT,
    type VARCHAR(10),
    system_prompt TEXT,
    user_prompt_template TEXT,
    variables TEXT NOT NULL,
    output_schema TEXT
);

INSERT INTO ai_common_prompt_variables (id, variables)
VALUES (1, '[]');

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
),
schemas(type, output_schema) AS (
    VALUES
    ('OPENAI', '{' || $schema$
  "type": "object",
  "additionalProperties": false,
  "properties": {
    "id": {
      "type": "number",
      "description": "link id given in the prompt"
    },
    "title": {
      "type": "string",
      "description": "title of the url contents"
    },
    "summary": {
      "type": "string",
      "description": "one-liner-summary of the url contents for the user who wants to see important information quickly"
    },
    "folderId": {
      "type": [
        "number",
        "null"
      ],
      "description": "folder id selected from the folders given in the prompt. Use null for 미분류."
    },
    "tags": {
      "type": "array",
      "description": "short keywords extracted from the URL contents",
      "items": {
        "type": "string"
      }
    },
    "todos": {
      "type": "array",
      "description": "reasonable tasks which the user should do if the URL content includes any task or deadline",
      "items": {
        "type": "object",
        "additionalProperties": false,
        "properties": {
          "title": {
            "type": "string",
            "description": "title of the todo within 50 characters, including spaces"
          },
          "reminderAt": {
            "type": [
              "string",
              "null"
            ],
            "format": "date-time",
            "description": "todo reminder datetime in UTC timezone. Use null if no reasonable reminder datetime exists."
          }
        },
        "required": [
          "title",
          "reminderAt"
        ]
      }
    }
  },
  "required": [
    "id",
    "title",
    "summary",
    "folderId",
    "tags",
    "todos"
  ]
}$schema$),
    ('GEMINI', '{' || $schema$
  "type": "object",
  "properties": {
    "id": {
      "type": "number",
      "description": "link id given in the prompt"
    },
    "title": {
      "type": "string",
      "description": "title of the url contents"
    },
    "summary": {
      "type": "string",
      "description": "one-liner-summary of the url contents for the user who wants to see important information quickly"
    },
    "folderId": {
      "type": "number",
      "description": "folder id selected from the folders given in the prompt. Use null for 미분류."
    },
    "tags": {
      "type": "array",
      "description": "short keywords extracted from the URL contents",
      "items": {
        "type": "string"
      }
    },
    "todos": {
      "type": "array",
      "description": "reasonable tasks which the user should do if the URL content includes any task or deadline",
      "items": {
        "type": "object",
        "properties": {
          "title": {
            "type": "string",
            "description": "title of the todo within 50 characters, including spaces"
          },
          "reminderAt": {
            "type": "string",
            "format": "date-time",
            "description": "todo reminder datetime in UTC timezone. Use null if no reasonable reminder datetime exists."
          }
        },
        "required": [
          "title",
          "reminderAt"
        ]
      }
    }
  },
  "required": [
    "id",
    "title",
    "summary",
    "folderId",
    "tags",
    "todos"
  ]
}$schema$),
    ('CLAUDE', '{' || $schema$
  "type": "object",
  "additionalProperties": false,
  "properties": {
    "id": {
      "type": "integer",
      "description": "link id given in the prompt"
    },
    "title": {
      "type": "string",
      "description": "title of the url contents"
    },
    "summary": {
      "type": "string",
      "description": "one-liner-summary of the url contents for the user who wants to see important information quickly"
    },
    "folderId": {
      "type": [
        "integer",
        "null"
      ],
      "description": "folder id selected from the folders given in the prompt. Use null for 미분류."
    },
    "tags": {
      "type": "array",
      "description": "short keywords extracted from the URL contents",
      "items": {
        "type": "string"
      }
    },
    "todos": {
      "type": "array",
      "description": "reasonable tasks which the user should do if the URL content includes any task or deadline",
      "items": {
        "type": "object",
        "additionalProperties": false,
        "properties": {
          "title": {
            "type": "string",
            "description": "title of the todo within 50 characters, including spaces"
          },
          "reminderAt": {
            "type": [
              "string",
              "null"
            ],
            "format": "date-time",
            "description": "todo reminder datetime in UTC timezone. Use null if no reasonable reminder datetime exists."
          }
        },
        "required": [
          "title",
          "reminderAt"
        ]
      }
    }
  },
  "required": [
    "id",
    "title",
    "summary",
    "folderId",
    "tags",
    "todos"
  ]
}$schema$)
)
INSERT INTO ai_prompt_specs (type, system_prompt, user_prompt_template, output_schema)
SELECT schemas.type, defaults.system_prompt, defaults.user_prompt_template, schemas.output_schema
FROM schemas CROSS JOIN defaults;
