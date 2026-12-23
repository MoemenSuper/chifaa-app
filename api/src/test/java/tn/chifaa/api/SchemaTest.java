package tn.chifaa.api;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The database keeps its own promises, even if the API had a bug. */
class SchemaTest extends ApiTest {

    @Test
    void hasTheTablesAndForeignKeysOfTheSpec() {
        assertThat(count("SELECT count(*) FROM information_schema.tables WHERE table_schema = 'public' AND table_type = 'BASE TABLE'")).isEqualTo(21);
        assertThat(count("SELECT count(*) FROM pg_constraint WHERE contype = 'f'")).isEqualTo(25);
    }

    @Test
    void namesAndPhonesExistOnlyInIdentities() {
        List<String> tables = db.sql("""
                SELECT DISTINCT table_name::text FROM information_schema.columns
                WHERE table_schema = 'public' AND (column_name LIKE 'phone%' OR column_name LIKE 'display_name%')""")
                .query(String.class).list();
        assertThat(tables).containsExactly("identities");
    }

    /** Fails when a column is added to schema.sql and forgotten in the documentation. */
    @Test
    void theDataDictionaryDescribesEveryColumn() throws Exception {
        String dictionary = Files.readString(Path.of("../docs/database/dictionnaire.md"));
        List<String> missing = db.sql("""
                        SELECT table_name || '.' || column_name FROM information_schema.columns
                        JOIN information_schema.tables USING (table_schema, table_name)
                        WHERE table_schema = 'public' AND table_type = 'BASE TABLE'""").query(String.class).stream()
                .filter(name -> {
                    String[] parts = name.split("\\.");
                    int start = dictionary.indexOf("\n## " + parts[0] + "\n");
                    int end = dictionary.indexOf("\n## ", start + 1);
                    return start < 0 || !dictionary.substring(start, end < 0 ? dictionary.length() : end).contains("| `" + parts[1] + "` |");
                }).toList();
        assertThat(missing).isEmpty();
    }

    @Test
    void theAccessLogCannotBeRewritten() {
        db.sql("INSERT INTO access_log (staff_id, table_name, record_ref, action, purpose) VALUES ('DS-01', 't', 'r', 'Read', 'Audit')").update();
        for (String sql : List.of("UPDATE access_log SET purpose = 'Other'", "DELETE FROM access_log", "TRUNCATE access_log")) {
            assertThatThrownBy(() -> db.sql(sql).update()).hasMessageContaining("append-only");
        }
    }
}
