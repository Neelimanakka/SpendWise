-- Back up first. Hibernate must have created the new columns on startup.
-- Run separately for each group of records whose original currency you have verified.
-- Set the IDs and code below before executing. Empty ID values change nothing.
USE spendwise_db;
SET @currency = '';
SET @transaction_id = NULL;
SET @budget_id = NULL;
START TRANSACTION;
UPDATE transactions
SET original_currency = @currency, snapshot_currency = @currency,
    exchange_rate = 1, converted_amount = amount
WHERE id = @transaction_id AND original_currency IS NULL
  AND @currency REGEXP '^[A-Z]{3}$';
UPDATE budgets
SET original_currency = @currency, snapshot_currency = @currency,
    exchange_rate = 1, converted_amount = amount
WHERE id = @budget_id AND original_currency IS NULL
  AND @currency REGEXP '^[A-Z]{3}$';
COMMIT;
-- rate_date remains NULL because the original record had no exchange-rate date.
SELECT id, user_id, amount FROM transactions WHERE original_currency IS NULL;
SELECT id, user_id, amount FROM budgets WHERE original_currency IS NULL;
