package com.datavault.etl.matching;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.util.*;

public class CategoryMatcher {
    private static final Logger log = LoggerFactory.getLogger(CategoryMatcher.class);

    private final Connection connection;

    private static final Map<String, Set<String>> MATCHING_RULES = Map.of(
            "Electronics", Set.of("East Category 1", "West Category 1"),
            "Clothing", Set.of("East Category 2", "West Category 2"),
            "Food", Set.of("East Category 3", "West Category 3"),
            "Books", Set.of("East Category 4", "West Category 4"),
            "Sports", Set.of("East Category 5", "West Category 5")
    );

    public CategoryMatcher(Connection connection) {
        this.connection = connection;
    }

    public int matchAndLinkCategories() throws SQLException {
        log.info("Starting category matching process...");

        initializeSameAsTables();

        Map<Long, CategoryInfo> categories = loadAllCategories();

        List<CategoryMatch> matches = findMatches(categories);

        if (matches.isEmpty()) {
            log.info("No category matches found");
            return 0;
        }

        createSameAsLinks(matches);

        createGoldenRecords(matches);

        log.info("Category matching completed: {} matches created", matches.size());
        return matches.size();
    }

    private void initializeSameAsTables() throws SQLException {
        String[] sqls = {
                """
            CREATE TABLE IF NOT EXISTS dv.lnk_category_same_as (
                lnk_category_same_as_id BIGSERIAL PRIMARY KEY,
                hub_category_id_1 BIGINT NOT NULL,
                hub_category_id_2 BIGINT NOT NULL,
                match_confidence NUMERIC(3,2),
                match_method VARCHAR(50),
                load_dts TIMESTAMPTZ NOT NULL DEFAULT now(),
                src_system TEXT NOT NULL,
                CONSTRAINT fk_lnk_cat_sameas_1 
                    FOREIGN KEY (hub_category_id_1) 
                    REFERENCES dv.hub_category(hub_category_id),
                CONSTRAINT fk_lnk_cat_sameas_2 
                    FOREIGN KEY (hub_category_id_2) 
                    REFERENCES dv.hub_category(hub_category_id),
                CONSTRAINT uq_lnk_cat_sameas 
                    UNIQUE (hub_category_id_1, hub_category_id_2),
                CONSTRAINT chk_no_self_link 
                    CHECK (hub_category_id_1 != hub_category_id_2)
            )
            """,

                """
            CREATE TABLE IF NOT EXISTS dv.hub_category_golden (
                hub_category_golden_id BIGSERIAL PRIMARY KEY,
                master_name VARCHAR(255) NOT NULL UNIQUE,
                load_dts TIMESTAMPTZ NOT NULL DEFAULT now(),
                src_system TEXT NOT NULL
            )
            """,

                """
            CREATE TABLE IF NOT EXISTS dv.lnk_category_golden (
                lnk_category_golden_id BIGSERIAL PRIMARY KEY,
                hub_category_golden_id BIGINT NOT NULL,
                hub_category_id BIGINT NOT NULL,
                is_primary BOOLEAN DEFAULT false,
                load_dts TIMESTAMPTZ NOT NULL DEFAULT now(),
                CONSTRAINT fk_lnk_cat_golden_master
                    FOREIGN KEY (hub_category_golden_id)
                    REFERENCES dv.hub_category_golden(hub_category_golden_id),
                CONSTRAINT fk_lnk_cat_golden_source
                    FOREIGN KEY (hub_category_id)
                    REFERENCES dv.hub_category(hub_category_id),
                CONSTRAINT uq_lnk_cat_golden
                    UNIQUE (hub_category_golden_id, hub_category_id)
            )
            """
        };

        try (Statement stmt = connection.createStatement()) {
            for (String sql : sqls) {
                stmt.execute(sql);
            }
            log.debug("Same-As tables initialized");
        }
    }

    private Map<Long, CategoryInfo> loadAllCategories() throws SQLException {
        String sql = """
            SELECT hc.hub_category_id, hc.category_bk, hc.src_instance, sc.name
            FROM dv.hub_category hc
            JOIN dv.sat_category sc ON hc.hub_category_id = sc.hub_category_id
            WHERE sc.eff_end_dts IS NULL
            """;

        Map<Long, CategoryInfo> categories = new HashMap<>();

        try (Statement stmt = connection.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                CategoryInfo info = new CategoryInfo(
                        rs.getLong("hub_category_id"),
                        rs.getString("name"),
                        rs.getString("src_instance")
                );
                categories.put(info.hubCategoryId, info);
            }
        }

        log.debug("Loaded {} categories from Data Vault", categories.size());
        return categories;
    }

    private List<CategoryMatch> findMatches(Map<Long, CategoryInfo> categories) {
        List<CategoryMatch> matches = new ArrayList<>();

        for (Map.Entry<String, Set<String>> rule : MATCHING_RULES.entrySet()) {
            String masterName = rule.getKey();
            Set<String> matchingNames = rule.getValue();

            List<CategoryInfo> matchedCategories = categories.values().stream()
                    .filter(c -> matchingNames.contains(c.name))
                    .toList();

            if (matchedCategories.size() >= 2) {
                for (int i = 0; i < matchedCategories.size(); i++) {
                    for (int j = i + 1; j < matchedCategories.size(); j++) {
                        CategoryMatch match = new CategoryMatch(
                                matchedCategories.get(i),
                                matchedCategories.get(j),
                                masterName,
                                1.0,
                                "RULE_BASED"
                        );
                        matches.add(match);
                        log.debug("Matched: {} <-> {} as '{}'",
                                matchedCategories.get(i).name,
                                matchedCategories.get(j).name,
                                masterName);
                    }
                }
            }
        }

        return matches;
    }

    private void createSameAsLinks(List<CategoryMatch> matches) throws SQLException {
        String sql = """
            INSERT INTO dv.lnk_category_same_as 
            (hub_category_id_1, hub_category_id_2, match_confidence, 
             match_method, load_dts, src_system)
            VALUES (?, ?, ?, ?, now(), 'ETL_MATCHER')
            ON CONFLICT (hub_category_id_1, hub_category_id_2) DO NOTHING
            """;

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (CategoryMatch match : matches) {
                long id1 = Math.min(match.cat1.hubCategoryId, match.cat2.hubCategoryId);
                long id2 = Math.max(match.cat1.hubCategoryId, match.cat2.hubCategoryId);

                ps.setLong(1, id1);
                ps.setLong(2, id2);
                ps.setBigDecimal(3, java.math.BigDecimal.valueOf(match.confidence));
                ps.setString(4, match.matchMethod);
                ps.addBatch();
            }

            int[] results = ps.executeBatch();
            long created = Arrays.stream(results).filter(r -> r > 0).count();
            log.info("Created {} Same-As links", created);
        }
    }

    private void createGoldenRecords(List<CategoryMatch> matches) throws SQLException {
        Map<String, List<CategoryMatch>> groupedMatches = new HashMap<>();
        for (CategoryMatch match : matches) {
            groupedMatches.computeIfAbsent(match.masterName, k -> new ArrayList<>()).add(match);
        }

        String insertGoldenSql = """
            INSERT INTO dv.hub_category_golden (master_name, load_dts, src_system)
            VALUES (?, now(), 'ETL_MATCHER')
            ON CONFLICT (master_name) DO NOTHING
            RETURNING hub_category_golden_id
            """;

        String linkGoldenSql = """
            INSERT INTO dv.lnk_category_golden 
            (hub_category_golden_id, hub_category_id, is_primary, load_dts)
            VALUES (?, ?, ?, now())
            ON CONFLICT (hub_category_golden_id, hub_category_id) DO NOTHING
            """;

        for (Map.Entry<String, List<CategoryMatch>> entry : groupedMatches.entrySet()) {
            String masterName = entry.getKey();
            List<CategoryMatch> groupMatches = entry.getValue();

            long goldenId = createOrGetGoldenRecord(masterName, insertGoldenSql);

            Set<Long> linkedCategories = new HashSet<>();
            try (PreparedStatement ps = connection.prepareStatement(linkGoldenSql)) {
                for (CategoryMatch match : groupMatches) {
                    if (linkedCategories.add(match.cat1.hubCategoryId)) {
                        ps.setLong(1, goldenId);
                        ps.setLong(2, match.cat1.hubCategoryId);
                        ps.setBoolean(3, false);
                        ps.addBatch();
                    }
                    if (linkedCategories.add(match.cat2.hubCategoryId)) {
                        ps.setLong(1, goldenId);
                        ps.setLong(2, match.cat2.hubCategoryId);
                        ps.setBoolean(3, false);
                        ps.addBatch();
                    }
                }
                ps.executeBatch();
            }

            log.debug("Golden Record '{}' linked with {} categories",
                    masterName, linkedCategories.size());
        }
    }

    private long createOrGetGoldenRecord(String masterName, String insertSql) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
            ps.setString(1, masterName);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getLong(1);
            }
        } catch (SQLException e) {
        }

        String fetchSql = "SELECT hub_category_golden_id FROM dv.hub_category_golden WHERE master_name = ?";
        try (PreparedStatement ps = connection.prepareStatement(fetchSql)) {
            ps.setString(1, masterName);
            ResultSet rs = ps.executeQuery();
            if (rs.next()) {
                return rs.getLong(1);
            }
        }

        throw new SQLException("Failed to create or fetch golden record for: " + masterName);
    }

    static class CategoryInfo {
        final long hubCategoryId;
        final String name;
        final String sourceInstance;

        CategoryInfo(long hubCategoryId, String name, String sourceInstance) {
            this.hubCategoryId = hubCategoryId;
            this.name = name;
            this.sourceInstance = sourceInstance;
        }
    }

    static class CategoryMatch {
        final CategoryInfo cat1;
        final CategoryInfo cat2;
        final String masterName;
        final double confidence;
        final String matchMethod;

        CategoryMatch(CategoryInfo cat1, CategoryInfo cat2, String masterName,
                      double confidence, String matchMethod) {
            this.cat1 = cat1;
            this.cat2 = cat2;
            this.masterName = masterName;
            this.confidence = confidence;
            this.matchMethod = matchMethod;
        }
    }
}