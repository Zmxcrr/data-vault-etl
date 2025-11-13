package com.datavault.etl;

import com.datavault.etl.matching.CategoryMatcher;
import com.datavault.etl.repository.DataVaultRepository;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.Properties;


public class DataVaultETL {
    private static final Logger log = LoggerFactory.getLogger(DataVaultETL.class);

    private final DataSource eastDataSource;
    private final DataSource westDataSource;
    private final DataSource dataVaultDataSource;
    private final boolean withMatching;

    public DataVaultETL(Properties config, boolean withMatching) {
        this.withMatching = withMatching;

        this.eastDataSource = createDataSource(
                config.getProperty("db.east.url"),
                config.getProperty("db.east.username"),
                config.getProperty("db.east.password"),
                "East Branch"
        );

        this.westDataSource = createDataSource(
                config.getProperty("db.west.url"),
                config.getProperty("db.west.username"),
                config.getProperty("db.west.password"),
                "West Branch"
        );

        this.dataVaultDataSource = createDataSource(
                config.getProperty("db.datavault.url"),
                config.getProperty("db.datavault.username"),
                config.getProperty("db.datavault.password"),
                "Data Vault"
        );
    }

    private DataSource createDataSource(String url, String username, String password, String poolName) {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(url);
        config.setUsername(username);
        config.setPassword(password);
        config.setPoolName(poolName);
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);
        config.setConnectionTimeout(30000);
        config.setIdleTimeout(600000);
        config.setMaxLifetime(1800000);

        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useServerPrepStmts", "true");
        config.addDataSourceProperty("reWriteBatchedInserts", "true");

        return new HikariDataSource(config);
    }

    public void runETL() throws SQLException {
        log.info("Starting Data Vault ETL process (matching: {})...", withMatching);
        Instant startTime = Instant.now();

        try (Connection dvConn = dataVaultDataSource.getConnection()) {
            dvConn.setAutoCommit(false);

            DataVaultRepository dvRepo = new DataVaultRepository(dvConn);
            WatermarkManager watermarkManager = new WatermarkManager(dvConn);

            log.info("Phase 1: Loading data from branches...");

            log.info("Loading data from East branch...");
            BranchLoader eastLoader = new BranchLoader(
                    eastDataSource,
                    dvRepo,
                    watermarkManager,
                    "EAST"
            );
            ETLStats eastStats = eastLoader.loadIncremental();
            log.info("East branch stats: {}", eastStats);

            log.info("Loading data from West branch...");
            BranchLoader westLoader = new BranchLoader(
                    westDataSource,
                    dvRepo,
                    watermarkManager,
                    "WEST"
            );
            ETLStats westStats = westLoader.loadIncremental();
            log.info("West branch stats: {}", westStats);

            dvConn.commit();
            log.info("Data loading phase completed");

            if (withMatching) {
                log.info("Phase 2: Category matching and synchronization...");
                CategoryMatcher categoryMatcher = new CategoryMatcher(dvConn);
                int matchCount = categoryMatcher.matchAndLinkCategories();
                dvConn.commit();
                log.info("Category matching completed: {} matches created", matchCount);
            }

            Instant endTime = Instant.now();
            long durationMs = Duration.between(startTime, endTime).toMillis();

            log.info("ETL process completed successfully in {} ms", durationMs);
            log.info("Total records loaded: {} customers, {} products, {} categories, {} deals",
                    eastStats.customers + westStats.customers,
                    eastStats.products + westStats.products,
                    eastStats.categories + westStats.categories,
                    eastStats.deals + westStats.deals);

        } catch (Exception e) {
            log.error("ETL process failed", e);
            throw e;
        }
    }

    public void close() {
        if (eastDataSource instanceof HikariDataSource) {
            ((HikariDataSource) eastDataSource).close();
        }
        if (westDataSource instanceof HikariDataSource) {
            ((HikariDataSource) westDataSource).close();
        }
        if (dataVaultDataSource instanceof HikariDataSource) {
            ((HikariDataSource) dataVaultDataSource).close();
        }
    }

    public static void main(String[] args) {
        DataVaultETL etl = null;
        try {
            Properties config = loadConfiguration();
            boolean withMatching = args.length > 0 && args[0].equals("--with-matching");

            etl = new DataVaultETL(config, withMatching);
            etl.runETL();

            log.info("ETL process finished successfully");
            System.exit(0);
        } catch (Exception e) {
            log.error("Fatal error in ETL process", e);
            System.exit(1);
        } finally {
            if (etl != null) {
                etl.close();
            }
        }
    }

    private static Properties loadConfiguration() throws IOException {
        Properties props = new Properties();
        try (InputStream input = DataVaultETL.class
                .getClassLoader()
                .getResourceAsStream("application.properties")) {
            if (input == null) {
                throw new IOException("Unable to find application.properties");
            }
            props.load(input);
        }
        return props;
    }

    public static class ETLStats {
        public int customers;
        public int products;
        public int categories;
        public int deals;
        public int dealItems;

        @Override
        public String toString() {
            return String.format("customers=%d, products=%d, categories=%d, deals=%d, dealItems=%d",
                    customers, products, categories, deals, dealItems);
        }
    }
}