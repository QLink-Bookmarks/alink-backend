ALTER TABLE ai_jobs ADD COLUMN fixed_folder_id BIGINT;

UPDATE ai_jobs
SET fixed_folder_id = substring(prompt FROM E'\n    ## Fixed Folder ID\n- ([0-9]+)\\Z')::BIGINT
WHERE status = 'P'
  AND prompt ~ E'\n    ## Fixed Folder ID\n- [0-9]+\\Z';
