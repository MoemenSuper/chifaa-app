package tn.chifaa.api.staff;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tn.chifaa.api.security.Access;

/** B7. Totals only. A figure about fewer than 5 people could point at someone, so it is replaced by null. */
@Tag(name = "B7 Dashboard")
@RestController
public class DashboardController {
    static final int SMALLEST_GROUP = 5;

    /** value is null when the group has fewer than 5 people. */
    public record Figure(String label, Double value) {
    }

    public record Dashboard(Double activeUsers, Double averageRating, List<Figure> topics, List<Figure> safetyEvents) {
    }

    private record Group(String label, double value, int people) {
        Double publishable() {
            return people < SMALLEST_GROUP ? null : value;
        }
    }

    private final JdbcClient db;

    DashboardController(JdbcClient db) {
        this.db = db;
    }

    @Access.Staff
    @GetMapping("/staff/dashboard")
    Dashboard read() {
        Group active = one("""
                SELECT 'active' AS label, count(*)::float8 AS value, count(*)::int AS people
                FROM users WHERE last_active_date >= CURRENT_DATE - 30""");
        Group rating = one("""
                SELECT 'rating' AS label, COALESCE(round(avg(user_feedback), 1), 0)::float8 AS value,
                       count(DISTINCT user_pid)::int AS people
                FROM messages JOIN chat_sessions USING (session_id) WHERE user_feedback IS NOT NULL""");
        List<Figure> topics = many("""
                SELECT topic_tag AS label, count(*)::float8 AS value, count(DISTINCT user_pid)::int AS people
                FROM messages JOIN chat_sessions USING (session_id)
                WHERE sender_role = 'User' AND topic_tag IS NOT NULL GROUP BY topic_tag ORDER BY value DESC""");
        // An event whose account was deleted has no person any more: it counts as one, to stay careful.
        List<Figure> events = many("""
                SELECT event_status AS label, count(*)::float8 AS value,
                       (count(DISTINCT user_pid) + (count(*) FILTER (WHERE user_pid IS NULL) > 0)::int)::int AS people
                FROM safety_events GROUP BY event_status
                ORDER BY array_position(ARRAY['Open','In progress','Resolved','Closed'], event_status::text)""");
        return new Dashboard(active.publishable(), rating.publishable(), topics, events);
    }

    private Group one(String sql) {
        return db.sql(sql).query(Group.class).single();
    }

    private List<Figure> many(String sql) {
        return db.sql(sql).query(Group.class).list().stream().map(g -> new Figure(g.label(), g.publishable())).toList();
    }
}
