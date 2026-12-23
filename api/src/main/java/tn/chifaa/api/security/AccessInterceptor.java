package tn.chifaa.api.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import tn.chifaa.api.ApiException;

/** Runs before every endpoint and applies the rule written in its {@link Access} annotation. */
@Configuration
public class AccessInterceptor implements HandlerInterceptor, WebMvcConfigurer {

    private final JdbcClient db;
    private final Tokens tokens;

    AccessInterceptor(JdbcClient db, Tokens tokens) {
        this.db = db;
        this.tokens = tokens;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(this);
    }

    /** The web server only looks for index.html at the root, so the back-office address is declared here. */
    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addRedirectViewController("/backoffice", "/backoffice/");
        registry.addViewController("/backoffice/").setViewName("forward:/backoffice/index.html");
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("X-Frame-Options", "DENY");
        if (!(handler instanceof HandlerMethod method) || !isOurs(method)) {
            // The back-office page loads nothing from elsewhere, so a script slipped into a text cannot run.
            if (request.getRequestURI().startsWith("/backoffice")) {
                response.setHeader("Content-Security-Policy", "default-src 'self'; base-uri 'none'; frame-ancestors 'none'");
            }
            return true; // static files, API documentation, error page
        }
        if (method.hasMethodAnnotation(Access.Public.class)) {
            return true;
        }
        response.setHeader("Cache-Control", "no-store");
        Access.User user = method.getMethodAnnotation(Access.User.class);
        Access.Staff staff = method.getMethodAnnotation(Access.Staff.class);
        if (user != null) {
            request.setAttribute("user", checkUser(request, user));
        } else if (staff != null) {
            request.setAttribute("staff", checkStaff(request, staff));
        } else {
            throw ApiException.forbidden("no_access_rule", "This endpoint has no access rule");
        }
        return true;
    }

    public static boolean isOurs(HandlerMethod method) {
        return method.getBeanType().getPackageName().startsWith("tn.chifaa");
    }

    private Access.UserCaller checkUser(HttpServletRequest request, Access.User rule) {
        UUID pid = UUID.fromString(tokens.read(bearer(request), Tokens.USER));
        // Also proves that the account still exists: a token outlives a deleted account.
        int found = db.sql("UPDATE users SET last_active_date = CURRENT_DATE WHERE user_pid = ?").param(pid).update();
        if (found == 0) {
            throw ApiException.unauthorized("invalid_token", "This account no longer exists");
        }
        List<String> consents = db.sql("SELECT consent_purpose FROM consents WHERE user_pid = ? AND consent_status = 'Given'")
                .param(pid).query(String.class).list();
        if (!rule.evenWithoutService() && !consents.contains(Access.SERVICE)) {
            throw ApiException.forbidden("service_consent_required", "The service consent was withdrawn");
        }
        if (!rule.consent().isEmpty() && !consents.contains(rule.consent())) {
            throw ApiException.forbidden("consent_required", "Consent required: " + rule.consent());
        }
        return new Access.UserCaller(pid);
    }

    private Access.StaffCaller checkStaff(HttpServletRequest request, Access.Staff rule) {
        String id = tokens.read(bearer(request), Tokens.STAFF);
        // The role is read from the database, not from the token, so a change applies at once.
        String role = db.sql("SELECT role FROM staff WHERE staff_id = ? AND active").param(id)
                .query(String.class).optional()
                .orElseThrow(() -> ApiException.unauthorized("invalid_token", "This account is disabled"));
        if (rule.value().length > 0 && !Arrays.asList(rule.value()).contains(role)) {
            throw ApiException.forbidden("role_not_allowed", "Your role cannot do this");
        }
        return new Access.StaffCaller(id, role);
    }

    private static String bearer(HttpServletRequest request) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw ApiException.unauthorized("login_required", "Login required");
        }
        return header.substring("Bearer ".length());
    }
}
