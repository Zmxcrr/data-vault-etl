package com.datavault.etl;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.Instant;

public class WatermarkManager {
    private static final Logger log = LoggerFactory.getLogger(WatermarkManager.class);

    private final Connection connection;

    public WatermarkManager(Connection connection) throws SQLException {
        this.connection = connection;
        initializeWatermarkTable();
    }

    private void initializeWatermarkTable() throws SQLException {
        String sql = "CREATE TABLE IF NOT EXISTS dv.etl_watermark ( " +
                "  branch_name VARCHAR(50) NOT NULL, " +
                "  entity_name VARCHAR(50) NOT NULL, " +
                "  last_watermark TIMESTAMPTZ NOT NULL DEFAULT '1970-01-01'::timestamptz, " +
                "  updated_at TIMESTAMPTZ NOT NULL DEFAULT now(), " +
                "  PRIMARY KEY (branch_name, entity_name) " +
                ")";

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(sql);
            log.debug("Watermark table initialized");
        }
    }

    public Instant getWatermark(String branchName, String entityName) throws SQLException {
        String sql = "SELECT last_watermark FROM dv.etl_watermark " +
                "WHERE branch_name = ? AND entity_name = ?";

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, branchName);
            ps.setString(2, entityName);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    Instant watermark = rs.getTimestamp("last_watermark").toInstant();
                    log.debug("Retrieved watermark for {}.{}: {}", branchName, entityName, watermark);
                    return watermark;
                }
            }
        }

        Instant epoch = Instant.ofEpochMilli(0);
        log.debug("No watermark found for {}.{}, using epoch", branchName, entityName);
        return epoch;
    }

    public void updateWatermark(String branchName, String entityName, Instant watermark)
            throws SQLException {
        String sql = "INSERT INTO dv.etl_watermark (branch_name, entity_name, last_watermark, updated_at) " +
                "VALUES (?, ?, ?, now()) " +
                "ON CONFLICT (branch_name, entity_name) " +
                "DO UPDATE SET last_watermark = EXCLUDED.last_watermark, " +
                "              updated_at = now()";

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, branchName);
            ps.setString(2, entityName);
            ps.setTimestamp(3, Timestamp.from(watermark));
            ps.executeUpdate();

            log.debug("Updated watermark for {}.{} to {}", branchName, entityName, watermark);
        }
    }
}