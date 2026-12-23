package tn.chifaa.api;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;

/** M6. Directory of services. Public: it holds no personal data and must help even without an account. */
@Tag(name = "M6 Directory")
@RestController
@RequestMapping("/organisations")
public class DirectoryController {

    public record Organisation(String orgId, String orgName, String serviceType, String governorate,
                               String contactPhone, String address, String cost, LocalDate verifiedDate,
                               List<String> serviceLanguages) {
    }

    private final JdbcClient db;

    DirectoryController(JdbcClient db) {
        this.db = db;
    }

    @Access.Public
    @GetMapping
    List<Organisation> list(@RequestParam(required = false) String governorate,
                            @RequestParam(required = false) String serviceType) {
        return db.sql("""
                        SELECT o.*, ARRAY(SELECT language::text FROM organisation_languages l
                                          WHERE l.org_id = o.org_id ORDER BY 1) AS languages
                        FROM organisations o
                        WHERE (:governorate::text IS NULL OR governorate = :governorate)
                          AND (:type::text IS NULL OR service_type = :type)
                        ORDER BY org_name""")
                .param("governorate", governorate).param("type", serviceType)
                .query((row, n) -> new Organisation(row.getString("org_id"), row.getString("org_name"),
                        row.getString("service_type"), row.getString("governorate"), row.getString("contact_phone"),
                        row.getString("address"), row.getString("cost"),
                        row.getObject("verified_date", LocalDate.class), HealthController.texts(row, "languages")))
                .list();
    }
}
