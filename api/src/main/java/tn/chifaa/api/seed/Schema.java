package tn.chifaa.api.seed;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;

/** Rebuilds an empty database from db/schema.sql. Everything it contained is lost. */
public final class Schema {

    public static void recreate(JdbcTemplate db) throws IOException {
        String script = new ClassPathResource("db/schema.sql").getContentAsString(StandardCharsets.UTF_8);
        db.execute("DROP SCHEMA public CASCADE; CREATE SCHEMA public;");
        db.execute(script);
    }

    private Schema() {
    }
}
