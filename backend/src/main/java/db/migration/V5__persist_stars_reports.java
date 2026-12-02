package db.migration;

import java.sql.Statement;
import java.util.List;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/** MySQL and H2 use different syntax for changing a column's type. Existing unit values are retained. */
public class V5__persist_stars_reports extends BaseJavaMigration {
    private static final String MYSQL_UNITS = "ALTER TABLE record_courses MODIFY COLUMN units DECIMAL(6,2)";
    private static final String H2_UNITS = "ALTER TABLE record_courses ALTER COLUMN units DECIMAL(6,2)";
    private static final List<String> ADDITIONS = List.of(
            "ALTER TABLE academic_records ADD COLUMN stars_report LONGTEXT",
            "ALTER TABLE requirements ADD COLUMN units_needed DECIMAL(6,2)",
            "ALTER TABLE requirements ADD CONSTRAINT ck_requirements_units_needed CHECK (units_needed IS NULL OR units_needed > 0)");

    @Override
    public Integer getChecksum() {
        return (MYSQL_UNITS + H2_UNITS + String.join(";", ADDITIONS)).hashCode();
    }

    @Override
    public void migrate(Context context) throws Exception {
        String database = context.getConnection().getMetaData().getDatabaseProductName();
        if (!database.equals("H2") && !database.equals("MySQL")) {
            throw new IllegalStateException("STARS persistence migration requires MySQL or H2");
        }
        try (Statement statement = context.getConnection().createStatement()) {
            statement.execute(database.equals("H2") ? H2_UNITS : MYSQL_UNITS);
            for (String sql : ADDITIONS) statement.execute(sql);
        }
    }
}
