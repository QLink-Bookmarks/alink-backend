ALTER TABLE ai_jobs
    ADD COLUMN fixed_folder_id BIGINT REFERENCES folders(id) ON DELETE SET NULL,
    ADD COLUMN system_prompt TEXT,
    ADD COLUMN output_schema TEXT;

UPDATE ai_jobs AS job
SET fixed_folder_id = folder.id
FROM folders AS folder
WHERE job.status = 'P'
  AND folder.id::TEXT = substring(job.prompt FROM E'\n    ## Fixed Folder ID\n- ([0-9]+)\\Z');
