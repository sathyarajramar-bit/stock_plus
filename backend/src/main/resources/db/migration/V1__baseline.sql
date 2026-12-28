-- Baseline migration. Establishes the Flyway schema history so that every later
-- module adds its tables through a versioned migration (V2 = auth, and so on).
-- Hibernate runs with ddl-auto=validate and never creates or alters tables.
COMMENT ON SCHEMA public IS 'StockPulse application schema';
