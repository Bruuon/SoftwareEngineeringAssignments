USE elm_point;

SET @point_cache_version_upgrade = (
    SELECT IF(COUNT(*) = 0,
        'ALTER TABLE point_accounts ADD COLUMN cache_version VARCHAR(36) NOT NULL DEFAULT ''''',
        'SELECT 1')
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'elm_point'
      AND TABLE_NAME = 'point_accounts'
      AND COLUMN_NAME = 'cache_version'
);
PREPARE point_cache_version_stmt FROM @point_cache_version_upgrade;
EXECUTE point_cache_version_stmt;
DEALLOCATE PREPARE point_cache_version_stmt;
