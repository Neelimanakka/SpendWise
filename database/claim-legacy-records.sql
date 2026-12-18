-- Run only after confirming who owns ALL unassigned records.
-- Replace the empty value with the registered owner's email.
USE spendwise_db;
SET @owner_email = '';
SET @owner_id = (SELECT id FROM users WHERE email = LOWER(TRIM(@owner_email)));
START TRANSACTION;
UPDATE transactions SET user_id = @owner_id WHERE user_id IS NULL AND @owner_id IS NOT NULL;
UPDATE budgets SET user_id = @owner_id WHERE user_id IS NULL AND @owner_id IS NOT NULL;
COMMIT;
SELECT COUNT(*) AS unassigned_transactions FROM transactions WHERE user_id IS NULL;
SELECT COUNT(*) AS unassigned_budgets FROM budgets WHERE user_id IS NULL;
