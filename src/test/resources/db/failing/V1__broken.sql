-- A migration that fails halfway. Used by FailedMigrationTest: the application must not start when a migration fails.
CREATE TABLE before_the_failure (id INT PRIMARY KEY);
THIS IS NOT VALID SQL;
