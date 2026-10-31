package db.migration;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;

/**
 * 把设备、任务、空间、告警表从 ry-vue 迁到各自 schema。
 * 跨库外键先丢掉。目标库由 db_accounts.sql 预先建好。
 */
public class V13__Split_remaining_schemas extends BaseJavaMigration {

    private static final String SOURCE = "ry-vue";

    private static final Map<String, String> TABLE_SCHEMA = new LinkedHashMap<>();

    static {
        for (String table : new String[]{
            "device", "device_cert", "device_group", "device_group_member",
            "device_param", "device_version", "gw_connection", "ota_task"
        }) {
            TABLE_SCHEMA.put(table, "mag_device");
        }
        for (String table : new String[]{
            "mission", "mission_device", "mission_event", "mission_plan", "mission_review",
            "mission_dispatch_item", "mag_waypoint_photo"
        }) {
            TABLE_SCHEMA.put(table, "mag_mission");
        }
        for (String table : new String[]{
            "spatial_object", "spatial_object_audit", "spatial_object_version", "spatial_geo_tree",
            "nav_result", "mag_coverage_cell", "gis_type_dict"
        }) {
            TABLE_SCHEMA.put(table, "mag_spatial");
        }
        for (String table : new String[]{"alarm", "audit_log"}) {
            TABLE_SCHEMA.put(table, "mag_alarm");
        }
        for (String table : new String[]{
            "image_meta", "imu_gnss", "mag_raw", "quality_report", "replay_event",
            "sys_device_telemetry", "telemetry_ingest_item", "transfer_chunk", "transfer_job"
        }) {
            TABLE_SCHEMA.put(table, "mag_tele");
        }
        for (String table : new String[]{
            "algo_deploy_target", "algo_field_test", "algo_fusion_config", "algo_library",
            "algo_scenario", "algo_sim_env", "algo_task", "algo_task_shard", "calib_coeff",
            "data_catalog", "data_source", "fp_library", "mag_map_history", "mag_map_product",
            "prod_job", "prod_node"
        }) {
            TABLE_SCHEMA.put(table, "mag_prod");
        }
    }

    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        for (String schema : new String[]{"mag_device", "mag_mission", "mag_spatial", "mag_alarm"}) {
            requireSchema(connection, schema);
        }
        dropCrossingForeignKeys(connection);
        for (Map.Entry<String, String> entry : TABLE_SCHEMA.entrySet()) {
            if (entry.getValue().equals("mag_tele") || entry.getValue().equals("mag_prod")) {
                continue;
            }
            moveIfPresent(connection, entry.getKey(), entry.getValue());
        }
    }

    private static void requireSchema(Connection connection, String schema) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME = ?")) {
            statement.setString(1, schema);
            try (ResultSet rows = statement.executeQuery()) {
                if (!rows.next()) {
                    throw new SQLException(schema + " 不存在。先执行 sql/phase0/db_accounts.sql 建库。");
                }
            }
        }
    }

    private static void dropCrossingForeignKeys(Connection connection) throws SQLException {
        String sql = """
            SELECT kcu.TABLE_SCHEMA, kcu.TABLE_NAME, kcu.CONSTRAINT_NAME,
                   kcu.REFERENCED_TABLE_SCHEMA, kcu.REFERENCED_TABLE_NAME
            FROM information_schema.KEY_COLUMN_USAGE kcu
            JOIN information_schema.TABLE_CONSTRAINTS tc
              ON tc.CONSTRAINT_SCHEMA = kcu.CONSTRAINT_SCHEMA
             AND tc.TABLE_NAME = kcu.TABLE_NAME
             AND tc.CONSTRAINT_NAME = kcu.CONSTRAINT_NAME
            WHERE tc.CONSTRAINT_TYPE = 'FOREIGN KEY'
              AND kcu.REFERENCED_TABLE_NAME IS NOT NULL
              AND kcu.TABLE_SCHEMA IN ('ry-vue', 'mag_tele', 'mag_prod', 'mag_device', 'mag_mission', 'mag_spatial', 'mag_alarm')
            """;
        Set<String> dropped = new LinkedHashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(sql)) {
            while (rows.next()) {
                String tableSchema = rows.getString(1);
                String table = rows.getString(2);
                String constraint = rows.getString(3);
                String referencedSchema = rows.getString(4);
                String referencedTable = rows.getString(5);
                String home = TABLE_SCHEMA.getOrDefault(table, tableSchema);
                String referencedHome = TABLE_SCHEMA.getOrDefault(referencedTable, referencedSchema);
                if (home.equals(referencedHome)) {
                    continue;
                }
                String key = tableSchema + "." + table + "." + constraint;
                if (!dropped.add(key)) {
                    continue;
                }
                execute(connection, "ALTER TABLE " + ident(tableSchema) + "." + ident(table)
                    + " DROP FOREIGN KEY " + ident(constraint));
            }
        }
    }

    private static void moveIfPresent(Connection connection, String table, String destination) throws SQLException {
        boolean inSource = tableExists(connection, SOURCE, table);
        boolean inDestination = tableExists(connection, destination, table);
        if (!inSource) {
            return;
        }
        if (inDestination) {
            long rows = countRows(connection, destination, table);
            if (rows > 0) {
                throw new SQLException(destination + "." + table + " 与 " + SOURCE + "." + table + " 同时有数据，停止搬迁");
            }
            execute(connection, "DROP TABLE " + ident(destination) + "." + ident(table));
        }
        execute(connection, "RENAME TABLE " + ident(SOURCE) + "." + ident(table)
            + " TO " + ident(destination) + "." + ident(table));
    }

    private static boolean tableExists(Connection connection, String schema, String table) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(
            "SELECT 1 FROM information_schema.TABLES WHERE TABLE_SCHEMA = ? AND TABLE_NAME = ?")) {
            statement.setString(1, schema);
            statement.setString(2, table);
            try (ResultSet rows = statement.executeQuery()) {
                return rows.next();
            }
        }
    }

    private static long countRows(Connection connection, String schema, String table) throws SQLException {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                 "SELECT COUNT(*) FROM " + ident(schema) + "." + ident(table))) {
            rows.next();
            return rows.getLong(1);
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static String ident(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_-]+")) {
            throw new IllegalArgumentException("非法标识符: " + name);
        }
        return "`" + name + "`";
    }
}
