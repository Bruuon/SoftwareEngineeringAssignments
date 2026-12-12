USE elm_wallet;

SET @wallet_ledger_version_upgrade = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE virtual_wallets ADD COLUMN ledger_version VARCHAR(36) NOT NULL DEFAULT ''''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'elm_wallet'
      AND TABLE_NAME = 'virtual_wallets'
      AND COLUMN_NAME = 'ledger_version'
);
PREPARE wallet_ledger_version_stmt FROM @wallet_ledger_version_upgrade;
EXECUTE wallet_ledger_version_stmt;
DEALLOCATE PREPARE wallet_ledger_version_stmt;
