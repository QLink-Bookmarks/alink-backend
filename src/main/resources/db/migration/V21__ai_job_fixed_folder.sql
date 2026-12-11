ALTER TABLE ai_jobs
    ADD COLUMN fixed_folder_id BIGINT,
    ADD COLUMN system_prompt TEXT,
    ADD COLUMN output_schema TEXT,
    ADD CONSTRAINT ai_jobs_fixed_folder_id_fkey FOREIGN KEY (fixed_folder_id) REFERENCES folders(id) ON DELETE SET NULL;

UPDATE ai_jobs AS job
SET fixed_folder_id = folder.id
FROM folders AS folder
WHERE job.status = 'P'
  AND folder.id::TEXT = substring(job.prompt FROM E'\n    ## Fixed Folder ID\n- ([0-9]+)\\Z');

CREATE INDEX ai_jobs_fixed_folder_id_idx ON ai_jobs(fixed_folder_id);
