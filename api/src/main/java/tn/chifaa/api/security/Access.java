package tn.chifaa.api.security;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Every endpoint carries exactly one of these annotations. An endpoint without one is refused:
 * forgetting a rule closes the door instead of leaving it open.
 */
public final class Access {

    public static final String HEALTH = "Health data";
    public static final String SURVEY = "Survey";
    public static final String SERVICE = "Service use";

    public static final String DATA_STEWARD = "Data steward";
    public static final String CLINICAL_REVIEWER = "Clinical reviewer";
    public static final String SAFETY_REVIEWER = "Safety reviewer";
    public static final String CONTENT_TEAM = "Content team";
    public static final String ADMIN = "Admin";

    /** No login needed. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Public {
    }

    /** A logged-in woman using the app. The "Service use" consent is required unless stated otherwise. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface User {
        /** Extra consent that must be active, for example "Health data". */
        String consent() default "";

        /** True only for "My data": she must still reach her rights after withdrawing her consent. */
        boolean evenWithoutService() default false;
    }

    /** A logged-in team member with one of these roles. Empty means any role. */
    @Target(ElementType.METHOD)
    @Retention(RetentionPolicy.RUNTIME)
    public @interface Staff {
        String[] value() default {};
    }

    public record UserCaller(java.util.UUID pid) {
    }

    public record StaffCaller(String id, String role) {
    }

    private Access() {
    }
}
