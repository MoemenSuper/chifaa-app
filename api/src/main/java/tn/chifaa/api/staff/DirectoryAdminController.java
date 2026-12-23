package tn.chifaa.api.staff;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.ApiException;
import tn.chifaa.api.security.Access;

/** B4. Directory management, with an alert when a service was not checked for 12 months. */
@Tag(name = "B4 Directory management")
@RestController
@RequestMapping("/staff/organisations")
public class DirectoryAdminController {

    public record Service(String orgId, String orgName, String serviceType, String governorate, String contactPhone,
                          String address, String cost, LocalDate verifiedDate, String verificationMethod,
                          List<String> serviceLanguages, boolean needsCheck) {
    }

    /** Creating or editing a service counts as a verification, so the method is always asked. */
    public record ServiceBody(@NotBlank @Size(max = 200) String orgName, @NotBlank String serviceType,
                              @NotBlank String governorate, @Size(max = 20) String contactPhone, String address,
                              @NotBlank String cost, @NotBlank String verificationMethod,
                              @NotEmpty Set<String> serviceLanguages) {
    }

    public record CheckBody(@NotBlank String verificationMethod) {
    }

    private final JdbcClient db;

    DirectoryAdminController(JdbcClient db) {
        this.db = db;
    }

    /** The safety reviewer reads the list to choose where to refer someone. */
    @Access.Staff({Access.CONTENT_TEAM, Access.SAFETY_REVIEWER})
    @GetMapping
    List<Service> list() {
        return db.sql("""
                        SELECT o.*, verified_date < CURRENT_DATE - INTERVAL '12 months' AS needs_check,
                               ARRAY(SELECT language::text FROM organisation_languages l
                                     WHERE l.org_id = o.org_id ORDER BY 1) AS languages
                        FROM organisations o ORDER BY needs_check DESC, org_name""")
                .query((row, n) -> new Service(row.getString("org_id"), row.getString("org_name"),
                        row.getString("service_type"), row.getString("governorate"), row.getString("contact_phone"),
                        row.getString("address"), row.getString("cost"), row.getObject("verified_date", LocalDate.class),
                        row.getString("verification_method"), List.of((String[]) row.getArray("languages").getArray()),
                        row.getBoolean("needs_check")))
                .list();
    }

    @Access.Staff(Access.CONTENT_TEAM)
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @Transactional
    void create(@Valid @RequestBody ServiceBody body) {
        String id = db.sql("""
                        INSERT INTO organisations (org_name, service_type, governorate, contact_phone, address, cost,
                                                   verified_date, verification_method)
                        VALUES (?, ?, ?, ?, ?, ?, CURRENT_DATE, ?) RETURNING org_id""")
                .params(body.orgName(), body.serviceType(), body.governorate(), body.contactPhone(), body.address(),
                        body.cost(), body.verificationMethod()).query(String.class).single();
        saveLanguages(id, body.serviceLanguages());
    }

    @Access.Staff(Access.CONTENT_TEAM)
    @PutMapping("/{id}")
    @Transactional
    void edit(@PathVariable String id, @Valid @RequestBody ServiceBody body) {
        int changed = db.sql("""
                        UPDATE organisations SET org_name = ?, service_type = ?, governorate = ?, contact_phone = ?,
                               address = ?, cost = ?, verified_date = CURRENT_DATE, verification_method = ?
                        WHERE org_id = ?""")
                .params(body.orgName(), body.serviceType(), body.governorate(), body.contactPhone(), body.address(),
                        body.cost(), body.verificationMethod(), id).update();
        if (changed == 0) {
            throw ApiException.notFound("Service");
        }
        db.sql("DELETE FROM organisation_languages WHERE org_id = ?").param(id).update();
        saveLanguages(id, body.serviceLanguages());
    }

    @Access.Staff(Access.CONTENT_TEAM)
    @PostMapping("/{id}/verify")
    void verify(@PathVariable String id, @Valid @RequestBody CheckBody body) {
        if (db.sql("UPDATE organisations SET verified_date = CURRENT_DATE, verification_method = ? WHERE org_id = ?")
                .params(body.verificationMethod(), id).update() == 0) {
            throw ApiException.notFound("Service");
        }
    }

    private void saveLanguages(String id, Set<String> languages) {
        languages.forEach(l -> db.sql("INSERT INTO organisation_languages VALUES (?, ?)").params(id, l).update());
    }
}
