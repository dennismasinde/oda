package io.madden;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Lets enum values be added later without a manual database migration.
 *
 * With {@code ddl-auto=update}, Hibernate creates H2 columns for enums as a fixed list of allowed values
 * and never changes that list afterwards, so a database created before a new value existed (for example
 * the DELIVERY role, or the REFUND_RESTOCK stock movement) would reject it. This turns every such ENUM
 * column into a plain VARCHAR once. It only touches H2, only columns that are still ENUM, and a failure
 * is logged rather than stopping the shop from starting.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class SchemaUpgrade implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaUpgrade.class);

    private final DataSource dataSource;

    public SchemaUpgrade(DataSource dataSource) { this.dataSource = dataSource; }

    @Override
    public void run(ApplicationArguments args) {
        try (Connection c = dataSource.getConnection()) {
            String url = c.getMetaData().getURL();
            if (url == null || !url.startsWith("jdbc:h2:")) return;   // other databases: handle enum changes in your own migration

            // Older Hibernate versions guard enum columns with CHECK (col IN ('A','B',...)); drop those too.
            List<String[]> enumChecks = new ArrayList<>();
            try (Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT tc.TABLE_NAME, tc.CONSTRAINT_NAME FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS tc "
                         + "JOIN INFORMATION_SCHEMA.CHECK_CONSTRAINTS cc ON cc.CONSTRAINT_SCHEMA = tc.CONSTRAINT_SCHEMA "
                         + "AND cc.CONSTRAINT_NAME = tc.CONSTRAINT_NAME "
                         + "WHERE tc.CONSTRAINT_SCHEMA = 'PUBLIC' AND tc.CONSTRAINT_TYPE = 'CHECK' "
                         + "AND UPPER(cc.CHECK_CLAUSE) LIKE '% IN (%'")) {
                while (rs.next()) enumChecks.add(new String[]{rs.getString(1), rs.getString(2)});
            }
            for (String[] chk : enumChecks) {
                try (Statement s = c.createStatement()) {
                    s.execute("ALTER TABLE \"" + chk[0] + "\" DROP CONSTRAINT \"" + chk[1] + "\"");
                    log.info("Schema upgrade: dropped enum check {} on {}", chk[1], chk[0]);
                } catch (SQLException e) {
                    log.warn("Schema upgrade: could not drop check {} on {}: {}", chk[1], chk[0], e.getMessage());
                }
            }

            List<String[]> enumColumns = new ArrayList<>();
            try (Statement s = c.createStatement();
                 ResultSet rs = s.executeQuery("SELECT TABLE_NAME, COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS "
                         + "WHERE TABLE_SCHEMA = 'PUBLIC' AND DATA_TYPE = 'ENUM'")) {
                while (rs.next()) enumColumns.add(new String[]{rs.getString(1), rs.getString(2)});
            }
            for (String[] col : enumColumns) {
                try (Statement s = c.createStatement()) {
                    s.execute("ALTER TABLE \"" + col[0] + "\" ALTER COLUMN \"" + col[1] + "\" SET DATA TYPE VARCHAR(32)");
                    log.info("Schema upgrade: {}.{} is now VARCHAR so new enum values can be stored", col[0], col[1]);
                } catch (SQLException e) {
                    log.warn("Schema upgrade: could not convert {}.{}: {}", col[0], col[1], e.getMessage());
                }
            }
        } catch (SQLException | RuntimeException e) {
            log.warn("Schema upgrade skipped: {}", e.toString());
        }
    }
}
