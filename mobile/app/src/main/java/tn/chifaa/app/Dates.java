package tn.chifaa.app;

import android.content.Context;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Shows the UTC dates of the API in the language and time zone of the phone. */
public final class Dates {

    public static String full(Context context, String iso) {
        return parse(iso).format(DateTimeFormatter.ofPattern("d MMMM yyyy", locale(context)));
    }

    public static String dayMonth(Context context, String iso) {
        return parse(iso).format(DateTimeFormatter.ofPattern("d/M", locale(context)));
    }

    public static String today(Context context) {
        String text = LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale(context)));
        return text.substring(0, 1).toUpperCase(locale(context)) + text.substring(1);
    }

    /** "2026-01-31" is already a day; "2026-01-31T09:00:00Z" is a moment, to convert to the local day. */
    static LocalDate parse(String iso) {
        return iso.length() == 10 ? LocalDate.parse(iso)
                : Instant.from(DateTimeFormatter.ISO_OFFSET_DATE_TIME.parse(iso)).atZone(ZoneId.systemDefault()).toLocalDate();
    }

    public static Locale locale(Context context) {
        return context.getResources().getConfiguration().getLocales().get(0);
    }

    private Dates() {
    }
}
