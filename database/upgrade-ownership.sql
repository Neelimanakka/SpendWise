-- Run after the updated application has created the ownership columns.
-- Back up the database before running this script.
USE spendwise_db;
DELIMITER //
CREATE PROCEDURE spendwise_remove_old_budget_index()
BEGIN
    DECLARE old_index VARCHAR(64);
    SELECT MIN(index_name) INTO old_index FROM (
        SELECT index_name FROM information_schema.statistics
        WHERE table_schema = DATABASE() AND table_name = 'budgets'
          AND non_unique = 0 AND index_name <> 'PRIMARY'
        GROUP BY index_name
        HAVING COUNT(*) = 2 AND SUM(column_name IN ('category','month_start')) = 2
    ) AS old_indexes;
    WHILE old_index IS NOT NULL DO
        SET @ddl = CONCAT('ALTER TABLE budgets DROP INDEX ', CHAR(96),
            REPLACE(old_index, CHAR(96), CONCAT(CHAR(96), CHAR(96))), CHAR(96));
        PREPARE statement FROM @ddl;
        EXECUTE statement;
        DEALLOCATE PREPARE statement;
        SELECT MIN(index_name) INTO old_index FROM (
            SELECT index_name FROM information_schema.statistics
            WHERE table_schema = DATABASE() AND table_name = 'budgets'
              AND non_unique = 0 AND index_name <> 'PRIMARY'
            GROUP BY index_name
            HAVING COUNT(*) = 2 AND SUM(column_name IN ('category','month_start')) = 2
        ) AS remaining_indexes;
    END WHILE;
END//
DELIMITER ;
CALL spendwise_remove_old_budget_index();
DROP PROCEDURE spendwise_remove_old_budget_index;
