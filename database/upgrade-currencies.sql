-- MySQL migration for an existing SpendWise database.
-- Back up first. Stop the application before running this script.
-- Run in MySQL Workbench with ALTER, CREATE and routine privileges.
USE spendwise_db;
DELIMITER //
CREATE PROCEDURE spendwise_add_currency_column(
    IN table_name_arg VARCHAR(64), IN column_name_arg VARCHAR(64), IN definition_arg VARCHAR(255))
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = DATABASE() AND table_name = table_name_arg AND column_name = column_name_arg
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', table_name_arg, '` ADD COLUMN `', column_name_arg, '` ', definition_arg);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END//
DELIMITER ;
CALL spendwise_add_currency_column('users', 'base_currency', 'VARCHAR(3) DEFAULT ''INR''');
CALL spendwise_add_currency_column('transactions', 'original_currency', 'VARCHAR(3) NULL');
CALL spendwise_add_currency_column('transactions', 'snapshot_currency', 'VARCHAR(3) NULL');
CALL spendwise_add_currency_column('transactions', 'exchange_rate', 'DECIMAL(30,16) NULL');
CALL spendwise_add_currency_column('transactions', 'rate_date', 'DATE NULL');
CALL spendwise_add_currency_column('transactions', 'converted_amount', 'DECIMAL(30,12) NULL');
CALL spendwise_add_currency_column('budgets', 'original_currency', 'VARCHAR(3) NULL');
CALL spendwise_add_currency_column('budgets', 'snapshot_currency', 'VARCHAR(3) NULL');
CALL spendwise_add_currency_column('budgets', 'exchange_rate', 'DECIMAL(30,16) NULL');
CALL spendwise_add_currency_column('budgets', 'rate_date', 'DATE NULL');
CALL spendwise_add_currency_column('budgets', 'converted_amount', 'DECIMAL(30,12) NULL');
DROP PROCEDURE spendwise_add_currency_column;

-- Widen the original application’s DECIMAL(12,2) columns only.
-- Other schemas are left unchanged for review.
SELECT table_name, numeric_precision, numeric_scale FROM information_schema.columns
WHERE table_schema = DATABASE() AND table_name IN ('transactions','budgets') AND column_name = 'amount';
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
    AND table_name = 'transactions' AND column_name = 'amount' AND numeric_precision = 12 AND numeric_scale = 2),
    'ALTER TABLE transactions MODIFY COLUMN amount DECIMAL(24,8) NOT NULL', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
SET @ddl = IF(EXISTS(SELECT 1 FROM information_schema.columns WHERE table_schema = DATABASE()
    AND table_name = 'budgets' AND column_name = 'amount' AND numeric_precision = 12 AND numeric_scale = 2),
    'ALTER TABLE budgets MODIFY COLUMN amount DECIMAL(24,8) NOT NULL', 'SELECT 1');
PREPARE stmt FROM @ddl;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

CREATE TABLE IF NOT EXISTS manual_rates (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    from_code VARCHAR(3) NOT NULL,
    to_code VARCHAR(3) NOT NULL,
    rate DECIMAL(30,16) NOT NULL,
    rate_date DATE NOT NULL,
    UNIQUE KEY uk_manual_rate_pair (user_id, from_code, to_code),
    CONSTRAINT fk_manual_rate_user FOREIGN KEY (user_id) REFERENCES users(id)
);
-- Original currency is deliberately left unknown for existing records.
-- Assign verified currencies with assign-legacy-currencies.sql.
