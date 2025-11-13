package com.datavault.etl.repository;

import com.datavault.etl.BranchLoader;
import com.datavault.etl.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.*;
import java.time.Instant;
import java.util.List;

public class DataVaultRepository {
    private static final Logger log = LoggerFactory.getLogger(DataVaultRepository.class);

    private final Connection connection;

    public DataVaultRepository(Connection connection) {
        this.connection = connection;
    }

    public void insertCustomers(List<Customer> customers, String branchName) throws SQLException {
        if (customers.isEmpty()) return;

        String hubSql = "INSERT INTO dv.hub_customer (customer_bk, load_dts, src_system, src_instance) " +
                "VALUES (?, ?, 'BRANCH', ?) " +
                "ON CONFLICT (customer_bk) DO NOTHING";

        String satSql = "INSERT INTO dv.sat_customer " +
                "(hub_customer_id, name, hashdiff, eff_start_dts, eff_end_dts, " +
                " load_dts, src_system, src_instance) " +
                "SELECT hc.hub_customer_id, ?, " +
                "       dv.calc_hashdiff(?), ?, NULL, ?, 'BRANCH', ? " +
                "FROM dv.hub_customer hc " +
                "WHERE hc.customer_bk = ? " +
                "AND NOT EXISTS ( " +
                "  SELECT 1 FROM dv.sat_customer sc " +
                "  WHERE sc.hub_customer_id = hc.hub_customer_id " +
                "  AND sc.hashdiff = dv.calc_hashdiff(?) " +
                "  AND sc.eff_end_dts IS NULL " +
                ")";

        try (PreparedStatement hubPs = connection.prepareStatement(hubSql);
             PreparedStatement satPs = connection.prepareStatement(satSql)) {

            Instant loadDts = Instant.now();

            for (Customer customer : customers) {
                hubPs.setObject(1, customer.getRowguid());
                hubPs.setTimestamp(2, Timestamp.from(loadDts));
                hubPs.setString(3, branchName);
                hubPs.addBatch();

                satPs.setString(1, customer.getName());
                satPs.setString(2, customer.getName());
                satPs.setTimestamp(3, Timestamp.from(customer.getModifiedDate()));
                satPs.setTimestamp(4, Timestamp.from(loadDts));
                satPs.setString(5, branchName);
                satPs.setObject(6, customer.getRowguid());
                satPs.setString(7, customer.getName());
                satPs.addBatch();
            }

            hubPs.executeBatch();
            satPs.executeBatch();
        }
    }

    public void insertProducts(List<Product> products, String branchName) throws SQLException {
        if (products.isEmpty()) return;

        String hubSql = "INSERT INTO dv.hub_product (product_bk, load_dts, src_system, src_instance) " +
                "VALUES (?, ?, 'BRANCH', ?) " +
                "ON CONFLICT (product_bk) DO NOTHING";

        String satSql = "INSERT INTO dv.sat_product " +
                "(hub_product_id, name, catalog_price, hashdiff, eff_start_dts, eff_end_dts, " +
                " load_dts, src_system, src_instance) " +
                "SELECT hp.hub_product_id, ?, ?, " +
                "       dv.calc_hashdiff(?, ?::text), ?, NULL, ?, 'BRANCH', ? " +
                "FROM dv.hub_product hp " +
                "WHERE hp.product_bk = ? " +
                "AND NOT EXISTS ( " +
                "  SELECT 1 FROM dv.sat_product sp " +
                "  WHERE sp.hub_product_id = hp.hub_product_id " +
                "  AND sp.hashdiff = dv.calc_hashdiff(?, ?::text) " +
                "  AND sp.eff_end_dts IS NULL " +
                ")";

        try (PreparedStatement hubPs = connection.prepareStatement(hubSql);
             PreparedStatement satPs = connection.prepareStatement(satSql)) {

            Instant loadDts = Instant.now();

            for (Product product : products) {
                hubPs.setObject(1, product.getRowguid());
                hubPs.setTimestamp(2, Timestamp.from(loadDts));
                hubPs.setString(3, branchName);
                hubPs.addBatch();

                satPs.setString(1, product.getName());
                satPs.setBigDecimal(2, product.getCatalogPrice());
                satPs.setString(3, product.getName());
                satPs.setBigDecimal(4, product.getCatalogPrice());
                satPs.setTimestamp(5, Timestamp.from(product.getModifiedDate()));
                satPs.setTimestamp(6, Timestamp.from(loadDts));
                satPs.setString(7, branchName);
                satPs.setObject(8, product.getRowguid());
                satPs.setString(9, product.getName());
                satPs.setBigDecimal(10, product.getCatalogPrice());
                satPs.addBatch();
            }

            hubPs.executeBatch();
            satPs.executeBatch();
        }
    }

    public void insertCategories(List<Category> categories, String branchName) throws SQLException {
        if (categories.isEmpty()) return;

        String hubSql = "INSERT INTO dv.hub_category (category_bk, load_dts, src_system, src_instance) " +
                "VALUES (?, ?, 'BRANCH', ?) " +
                "ON CONFLICT (category_bk) DO NOTHING";

        String satSql = "INSERT INTO dv.sat_category " +
                "(hub_category_id, name, hashdiff, eff_start_dts, eff_end_dts, " +
                " load_dts, src_system, src_instance) " +
                "SELECT hc.hub_category_id, ?, " +
                "       dv.calc_hashdiff(?), ?, NULL, ?, 'BRANCH', ? " +
                "FROM dv.hub_category hc " +
                "WHERE hc.category_bk = ? " +
                "AND NOT EXISTS ( " +
                "  SELECT 1 FROM dv.sat_category sc " +
                "  WHERE sc.hub_category_id = hc.hub_category_id " +
                "  AND sc.hashdiff = dv.calc_hashdiff(?) " +
                "  AND sc.eff_end_dts IS NULL " +
                ")";

        try (PreparedStatement hubPs = connection.prepareStatement(hubSql);
             PreparedStatement satPs = connection.prepareStatement(satSql)) {

            Instant loadDts = Instant.now();

            for (Category category : categories) {
                hubPs.setObject(1, category.getRowguid());
                hubPs.setTimestamp(2, Timestamp.from(loadDts));
                hubPs.setString(3, branchName);
                hubPs.addBatch();

                satPs.setString(1, category.getName());
                satPs.setString(2, category.getName());
                satPs.setTimestamp(3, Timestamp.from(category.getModifiedDate()));
                satPs.setTimestamp(4, Timestamp.from(loadDts));
                satPs.setString(5, branchName);
                satPs.setObject(6, category.getRowguid());
                satPs.setString(7, category.getName());
                satPs.addBatch();
            }

            hubPs.executeBatch();
            satPs.executeBatch();
        }
    }

    public void insertProductCategoryLinks(List<BranchLoader.ProductCategoryLink> links,
                                           String branchName) throws SQLException {
        if (links.isEmpty()) return;

        String sql = "INSERT INTO dv.lnk_product_category " +
                "(hub_product_id, hub_category_id, load_dts, src_system, src_instance) " +
                "SELECT hp.hub_product_id, hc.hub_category_id, ?, 'BRANCH', ? " +
                "FROM dv.hub_product hp, dv.hub_category hc " +
                "WHERE hp.product_bk = ? AND hc.category_bk = ? " +
                "ON CONFLICT (hub_product_id, hub_category_id) DO NOTHING";

        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            Instant loadDts = Instant.now();

            for (BranchLoader.ProductCategoryLink link : links) {
                ps.setTimestamp(1, Timestamp.from(loadDts));
                ps.setString(2, branchName);
                ps.setObject(3, link.getProductGuid());
                ps.setObject(4, link.getCategoryGuid());
                ps.addBatch();
            }

            ps.executeBatch();
        }
    }

    public void insertDeals(List<Deal> deals, String branchName) throws SQLException {
        if (deals.isEmpty()) return;

        Instant loadDts = Instant.now();

        String hubDealSql = "INSERT INTO dv.hub_deal (deal_bk, load_dts, src_system, src_instance) " +
                "VALUES (?, ?, 'BRANCH', ?) " +
                "ON CONFLICT (deal_bk) DO NOTHING";

        String lnkCustomerDealSql = "INSERT INTO dv.lnk_customer_deal " +
                "(hub_customer_id, hub_deal_id, load_dts, src_system, src_instance) " +
                "SELECT hc.hub_customer_id, hd.hub_deal_id, ?, 'BRANCH', ? " +
                "FROM dv.hub_customer hc, dv.hub_deal hd " +
                "WHERE hc.customer_bk = ? AND hd.deal_bk = ? " +
                "ON CONFLICT (hub_customer_id, hub_deal_id) DO NOTHING";

        String satDealSql = "INSERT INTO dv.sat_deal " +
                "(lnk_customer_deal_id, deal_date, total_amount, hashdiff, " +
                " eff_start_dts, eff_end_dts, load_dts, src_system, src_instance) " +
                "SELECT lcd.lnk_customer_deal_id, ?, ?, " +
                "       dv.calc_hashdiff(?::text, ?::text), " +
                "       ?, NULL, ?, 'BRANCH', ? " +
                "FROM dv.lnk_customer_deal lcd " +
                "JOIN dv.hub_customer hc ON lcd.hub_customer_id = hc.hub_customer_id " +
                "JOIN dv.hub_deal hd ON lcd.hub_deal_id = hd.hub_deal_id " +
                "WHERE hc.customer_bk = ? AND hd.deal_bk = ? " +
                "AND NOT EXISTS ( " +
                "  SELECT 1 FROM dv.sat_deal sd " +
                "  WHERE sd.lnk_customer_deal_id = lcd.lnk_customer_deal_id " +
                "  AND sd.hashdiff = dv.calc_hashdiff(?::text, ?::text) " +
                "  AND sd.eff_end_dts IS NULL " +
                ")";

        try (PreparedStatement hubDealPs = connection.prepareStatement(hubDealSql);
             PreparedStatement lnkCustDealPs = connection.prepareStatement(lnkCustomerDealSql);
             PreparedStatement satDealPs = connection.prepareStatement(satDealSql)) {

            for (Deal deal : deals) {
                hubDealPs.setObject(1, deal.getDealGuid());
                hubDealPs.setTimestamp(2, Timestamp.from(loadDts));
                hubDealPs.setString(3, branchName);
                hubDealPs.addBatch();

                lnkCustDealPs.setTimestamp(1, Timestamp.from(loadDts));
                lnkCustDealPs.setString(2, branchName);
                lnkCustDealPs.setObject(3, deal.getCustomerGuid());
                lnkCustDealPs.setObject(4, deal.getDealGuid());
                lnkCustDealPs.addBatch();

                satDealPs.setTimestamp(1, Timestamp.from(deal.getDealDate()));
                satDealPs.setBigDecimal(2, deal.getTotalAmount());
                satDealPs.setString(3, deal.getDealDate().toString());
                satDealPs.setBigDecimal(4, deal.getTotalAmount());
                satDealPs.setTimestamp(5, Timestamp.from(deal.getModifiedDate()));
                satDealPs.setTimestamp(6, Timestamp.from(loadDts));
                satDealPs.setString(7, branchName);
                satDealPs.setObject(8, deal.getCustomerGuid());
                satDealPs.setObject(9, deal.getDealGuid());
                satDealPs.setString(10, deal.getDealDate().toString());
                satDealPs.setBigDecimal(11, deal.getTotalAmount());
                satDealPs.addBatch();
            }

            hubDealPs.executeBatch();
            lnkCustDealPs.executeBatch();
            satDealPs.executeBatch();
        }

        insertAllDealItems(deals, branchName, loadDts);
    }

    private void insertAllDealItems(List<Deal> deals, String branchName, Instant loadDts)
            throws SQLException {

        int totalItems = deals.stream().mapToInt(d -> d.getItems().size()).sum();
        if (totalItems == 0) return;

        String lnkSql = "INSERT INTO dv.lnk_deal_product " +
                "(hub_deal_id, hub_product_id, load_dts, src_system, src_instance) " +
                "SELECT hd.hub_deal_id, hp.hub_product_id, ?, 'BRANCH', ? " +
                "FROM dv.hub_deal hd, dv.hub_product hp " +
                "WHERE hd.deal_bk = ? AND hp.product_bk = ? " +
                "ON CONFLICT (hub_deal_id, hub_product_id) DO NOTHING";

        String satSql = "INSERT INTO dv.sat_deal_product " +
                "(lnk_deal_product_id, quantity, unit_price, hashdiff, " +
                " eff_start_dts, eff_end_dts, load_dts, src_system, src_instance) " +
                "SELECT ldp.lnk_deal_product_id, ?, ?, " +
                "       dv.calc_hashdiff(?::text, ?::text), " +
                "       ?, NULL, ?, 'BRANCH', ? " +
                "FROM dv.lnk_deal_product ldp " +
                "JOIN dv.hub_deal hd ON ldp.hub_deal_id = hd.hub_deal_id " +
                "JOIN dv.hub_product hp ON ldp.hub_product_id = hp.hub_product_id " +
                "WHERE hd.deal_bk = ? AND hp.product_bk = ? " +
                "AND NOT EXISTS ( " +
                "  SELECT 1 FROM dv.sat_deal_product sdp " +
                "  WHERE sdp.lnk_deal_product_id = ldp.lnk_deal_product_id " +
                "  AND sdp.hashdiff = dv.calc_hashdiff(?::text, ?::text) " +
                "  AND sdp.eff_end_dts IS NULL " +
                ")";

        try (PreparedStatement lnkPs = connection.prepareStatement(lnkSql);
             PreparedStatement satPs = connection.prepareStatement(satSql)) {

            for (Deal deal : deals) {
                for (DealItem item : deal.getItems()) {
                    lnkPs.setTimestamp(1, Timestamp.from(loadDts));
                    lnkPs.setString(2, branchName);
                    lnkPs.setObject(3, deal.getDealGuid());
                    lnkPs.setObject(4, item.getProductGuid());
                    lnkPs.addBatch();

                    satPs.setInt(1, item.getQuantity());
                    satPs.setBigDecimal(2, item.getUnitPrice());
                    satPs.setString(3, String.valueOf(item.getQuantity()));
                    satPs.setBigDecimal(4, item.getUnitPrice());
                    satPs.setTimestamp(5, Timestamp.from(loadDts));
                    satPs.setTimestamp(6, Timestamp.from(loadDts));
                    satPs.setString(7, branchName);
                    satPs.setObject(8, deal.getDealGuid());
                    satPs.setObject(9, item.getProductGuid());
                    satPs.setString(10, String.valueOf(item.getQuantity()));
                    satPs.setBigDecimal(11, item.getUnitPrice());
                    satPs.addBatch();
                }
            }

            lnkPs.executeBatch();
            satPs.executeBatch();
        }
    }
}