package tn.chifaa.app.data;

import android.content.Context;
import com.google.gson.JsonParseException;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import com.google.gson.reflect.TypeToken;

/**
 * Keeps the directory, the help resources and the sheets already read, as JSON files, for use without a network.
 * Health data, conversations and the profile are never written here.
 */
public class OfflineCache {
    private static final String SHEET = "sheet_";
    private final File folder;

    public OfflineCache(Context context) {
        folder = new File(context.getFilesDir(), "offline");
        folder.mkdirs();
    }

    public void saveDirectory(List<Models.Organisation> list) {
        write("directory.json", list);
    }

    public List<Models.Organisation> directory() {
        return readList("directory.json", new TypeToken<List<Models.Organisation>>() { }.getType());
    }

    public void saveHelp(List<Models.HelpResource> list) {
        write("help.json", list);
    }

    public List<Models.HelpResource> help() {
        return readList("help.json", new TypeToken<List<Models.HelpResource>>() { }.getType());
    }

    public void saveSheet(Models.Sheet sheet) {
        write(SHEET + sheet.contentId + ".json", sheet);
    }

    public Models.Sheet sheet(String id) {
        Models.Sheet sheet = read(SHEET + id + ".json", Models.Sheet.class);
        return sheet == null || expired(sheet) ? null : sheet;
    }

    /** A sheet that was withdrawn by the reviewers must disappear from the phone too. */
    public void forgetSheet(String id) {
        new File(folder, SHEET + id + ".json").delete();
    }

    public List<Models.SheetSummary> sheets() {
        List<Models.SheetSummary> sheets = new ArrayList<>();
        String[] names = folder.list((dir, name) -> name.startsWith(SHEET));
        for (String name : names == null ? new String[0] : names) {
            Models.Sheet sheet = read(name, Models.Sheet.class);
            if (sheet != null && !expired(sheet)) {
                sheets.add(sheet);
            }
        }
        sheets.sort((a, b) -> a.title.compareTo(b.title));
        return sheets;
    }

    public void clear() {
        File[] files = folder.listFiles();
        for (File file : files == null ? new File[0] : files) {
            file.delete();
        }
    }

    /** The expiry rule of the library also applies without a network. ISO dates sort like text. */
    private static boolean expired(Models.Sheet sheet) {
        return sheet.expiryDate == null || sheet.expiryDate.compareTo(LocalDate.now().toString()) < 0;
    }

    private void write(String name, Object value) {
        try {
            Files.write(new File(folder, name).toPath(), ApiClient.JSON.toJson(value).getBytes(StandardCharsets.UTF_8));
        } catch (IOException e) {
            // Storage full: the app still works online.
        }
    }

    private <T> T read(String name, Type type) {
        try {
            byte[] bytes = Files.readAllBytes(new File(folder, name).toPath());
            return ApiClient.JSON.fromJson(new String(bytes, StandardCharsets.UTF_8), type);
        } catch (IOException | JsonParseException e) {
            return null;
        }
    }

    private <T> List<T> readList(String name, Type type) {
        List<T> list = read(name, type);
        return list == null ? new ArrayList<>() : list;
    }
}
