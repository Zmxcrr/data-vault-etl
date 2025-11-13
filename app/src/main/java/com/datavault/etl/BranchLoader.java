package com.datavault.etl;

import com.datavault.etl.model.*;
import com.datavault.etl.repository.DataVaultRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.sql.DataSource;
import java.sql.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class BranchLoader {
    private static final Logger log = LoggerFactory.getLogger(BranchLoader.class);
    private static final int BATCH_SIZE = 1000;

    private final DataSource sourceDataSource;
    private final DataVaultRepository dvRepo;
    private final WatermarkManager watermarkManager;
    private final String branchName;

    public BranchLoader(DataSource sourceDataSource,
                        DataVaultRepository dvRepo,
                        WatermarkManager watermarkManager,
                        String branchName) {
        this.sourceDataSource = sourceDataSource;
        this.dvRepo = dvRepo;
        this.watermarkManager = watermarkManager;
        this.branchName = branchName;
    }

    public DataVaultETL.ETLStats loadIncremental() throws SQLException {
        DataVaultETL.ETLStats stats = new DataVaultETL.ETLStats();

        try (Connection sourceConn = sourceDataSource.getConnection()) {
            sourceConn.setAutoCommit(false);
            sourceConn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);

            Instant customerWatermark = watermarkManager.getWatermark(branchName, "customer");
            Instant productWatermark = watermarkManager.getWatermark(branchName, "product");
            Instant categoryWatermark = watermarkManager.getWatermark(branchName, "category");
            Instant dealWatermark = watermarkManager.getWatermark(branchName, "deal");

            Instant newWatermark = Instant.now();

            stats.customers = loadCustomers(sourceConn, customerWatermark);
            stats.products = loadProducts(sourceConn, productWatermark);
            stats.categories = loadCategories(sourceConn, categoryWatermark);

            loadProductCategoryLinks(sourceConn);

            LoadDealResult dealResult = loadDeals(sourceConn, dealWatermark);
            stats.deals = dealResult.dealCount;
            stats.dealItems = dealResult.itemCount;

            watermarkManager.updateWatermark(branchName, "customer", newWatermark);
            watermarkManager.updateWatermark(branchName, "product", newWatermark);
            watermarkManager.updateWatermark(branchName, "category", newWatermark);
            watermarkManager.updateWatermark(branchName, "deal", newWatermark);

            log.info("Branch {} loaded successfully", branchName);
        }

        return stats;
    }

    private int loadCustomers(Connection conn, Instant watermark) throws SQLException {
        String sql = "SELECT name, rowguid, modified_date " +
                "FROM customer WHERE modified_date > ? ORDER BY modified_date";

        List<Customer> batch = new ArrayList<>(BATCH_SIZE);
        int count = 0;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.from(watermark));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Customer customer = new Customer(
                            rs.getString("name"),
                            (UUID) rs.getObject("rowguid"),
                            rs.getTimestamp("modified_date").toInstant()
                    );

                    batch.add(customer);
                    count++;

                    if (batch.size() >= BATCH_SIZE) {
                        dvRepo.insertCustomers(batch, branchName);
                        batch.clear();
                    }
                }

                if (!batch.isEmpty()) {
                    dvRepo.insertCustomers(batch, branchName);
                }
            }
        }

        log.debug("Loaded {} customers from {}", count, branchName);
        return count;
    }

    private int loadProducts(Connection conn, Instant watermark) throws SQLException {
        String sql = "SELECT name, catalog_price, rowguid, modified_date " +
                "FROM product WHERE modified_date > ? ORDER BY modified_date";

        List<Product> batch = new ArrayList<>(BATCH_SIZE);
        int count = 0;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.from(watermark));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Product product = new Product(
                            rs.getString("name"),
                            rs.getBigDecimal("catalog_price"),
                            (UUID) rs.getObject("rowguid"),
                            rs.getTimestamp("modified_date").toInstant()
                    );

                    batch.add(product);
                    count++;

                    if (batch.size() >= BATCH_SIZE) {
                        dvRepo.insertProducts(batch, branchName);
                        batch.clear();
                    }
                }

                if (!batch.isEmpty()) {
                    dvRepo.insertProducts(batch, branchName);
                }
            }
        }

        log.debug("Loaded {} products from {}", count, branchName);
        return count;
    }

    private int loadCategories(Connection conn, Instant watermark) throws SQLException {
        String sql = "SELECT name, rowguid, modified_date " +
                "FROM category WHERE modified_date > ? ORDER BY modified_date";

        List<Category> batch = new ArrayList<>(BATCH_SIZE);
        int count = 0;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.from(watermark));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Category category = new Category(
                            rs.getString("name"),
                            (UUID) rs.getObject("rowguid"),
                            rs.getTimestamp("modified_date").toInstant()
                    );

                    batch.add(category);
                    count++;

                    if (batch.size() >= BATCH_SIZE) {
                        dvRepo.insertCategories(batch, branchName);
                        batch.clear();
                    }
                }

                if (!batch.isEmpty()) {
                    dvRepo.insertCategories(batch, branchName);
                }
            }
        }

        log.debug("Loaded {} categories from {}", count, branchName);
        return count;
    }

    private void loadProductCategoryLinks(Connection conn) throws SQLException {
        String sql = "SELECT p.rowguid as product_guid, c.rowguid as category_guid " +
                "FROM product_category pc " +
                "JOIN product p ON pc.product_id = p.product_id " +
                "JOIN category c ON pc.category_id = c.category_id";

        int count = 0;

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            List<ProductCategoryLink> batch = new ArrayList<>(BATCH_SIZE);

            while (rs.next()) {
                ProductCategoryLink link = new ProductCategoryLink(
                        (UUID) rs.getObject("product_guid"),
                        (UUID) rs.getObject("category_guid")
                );

                batch.add(link);
                count++;

                if (batch.size() >= BATCH_SIZE) {
                    dvRepo.insertProductCategoryLinks(batch, branchName);
                    batch.clear();
                }
            }

            if (!batch.isEmpty()) {
                dvRepo.insertProductCategoryLinks(batch, branchName);
            }
        }

        log.debug("Loaded {} product-category links from {}", count, branchName);
    }

    private LoadDealResult loadDeals(Connection conn, Instant watermark) throws SQLException {
        String sql = "SELECT d.deal_id, d.deal_date, d.total_amount, " +
                "       d.rowguid as deal_guid, d.modified_date, " +
                "       c.rowguid as customer_guid " +
                "FROM deal d " +
                "JOIN customer c ON d.customer_id = c.customer_id " +
                "WHERE d.modified_date > ? " +
                "ORDER BY d.modified_date";

        List<Deal> batch = new ArrayList<>(BATCH_SIZE);
        int dealCount = 0;
        int itemCount = 0;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTimestamp(1, Timestamp.from(watermark));

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    UUID customerGuid = (UUID) rs.getObject("customer_guid");
                    UUID dealGuid = (UUID) rs.getObject("deal_guid");
                    int dealId = rs.getInt("deal_id");

                    Deal deal = new Deal(
                            customerGuid,
                            dealGuid,
                            rs.getTimestamp("deal_date").toInstant(),
                            rs.getBigDecimal("total_amount"),
                            rs.getTimestamp("modified_date").toInstant()
                    );

                    itemCount += loadDealItems(conn, dealId, deal);

                    batch.add(deal);
                    dealCount++;

                    if (batch.size() >= BATCH_SIZE) {
                        dvRepo.insertDeals(batch, branchName);
                        batch.clear();
                    }
                }

                if (!batch.isEmpty()) {
                    dvRepo.insertDeals(batch, branchName);
                }
            }
        }

        log.debug("Loaded {} deals with {} items from {}", dealCount, itemCount, branchName);
        return new LoadDealResult(dealCount, itemCount);
    }

    private int loadDealItems(Connection conn, int dealId, Deal deal) throws SQLException {
        String sql = "SELECT di.quantity, di.unit_price, " +
                "       p.rowguid as product_guid " +
                "FROM deal_item di " +
                "JOIN product p ON di.product_id = p.product_id " +
                "WHERE di.deal_id = ?";

        int count = 0;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, dealId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    DealItem item = new DealItem(
                            deal.getDealGuid(),
                            (UUID) rs.getObject("product_guid"),
                            rs.getInt("quantity"),
                            rs.getBigDecimal("unit_price")
                    );
                    deal.addItem(item);
                    count++;
                }
            }
        }

        return count;
    }

    public static class ProductCategoryLink {
        private final UUID productGuid;
        private final UUID categoryGuid;

        public ProductCategoryLink(UUID productGuid, UUID categoryGuid) {
            this.productGuid = productGuid;
            this.categoryGuid = categoryGuid;
        }

        public UUID getProductGuid() { return productGuid; }
        public UUID getCategoryGuid() { return categoryGuid; }
    }

    private static class LoadDealResult {
        final int dealCount;
        final int itemCount;

        LoadDealResult(int dealCount, int itemCount) {
            this.dealCount = dealCount;
            this.itemCount = itemCount;
        }
    }
}