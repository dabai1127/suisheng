package cn.suisheng.prompt;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class Drafts {
    final SharedPreferences prefs;
    final List<String> ids = new ArrayList<>();
    String current;

    Drafts(SharedPreferences prefs) {
        this.prefs = prefs;
        for (String id : prefs.getString("drafts", "").split(",")) if (!id.isEmpty()) ids.add(id);
        if (ids.isEmpty()) create(prefs.getString("script", ""));
        current = ids.get(0);
    }

    String body(String id) { return prefs.getString("body." + id, ""); }
    String title(String id) { return prefs.getString("title." + id, ""); }
    String label(String id) {
        String title = title(id).trim();
        if (!title.isEmpty()) return title;
        String text = body(id).trim();
        return text.isEmpty() ? "未命名台本" : text.substring(0, Math.min(18, text.length())).split("\\n")[0];
    }

    void save(String title, String body) {
        prefs.edit().putString("title." + current, title).putString("body." + current, body)
                .putString("script", body).apply();
    }

    void select(String id) {
        ids.remove(id);
        ids.add(0, id);
        current = id;
        prefs.edit().putString("drafts", String.join(",", ids)).putString("script", body(id)).apply();
    }

    void create(String text) {
        current = UUID.randomUUID().toString();
        ids.add(0, current);
        prefs.edit().putString("drafts", String.join(",", ids)).putString("script", text)
                .putString("body." + current, text).apply();
    }

    void delete(String id) {
        ids.remove(id);
        if (ids.isEmpty()) ids.add(UUID.randomUUID().toString());
        current = ids.get(0);
        prefs.edit().remove("body." + id).remove("title." + id)
                .putString("drafts", String.join(",", ids)).putString("script", body(current)).apply();
    }
}
