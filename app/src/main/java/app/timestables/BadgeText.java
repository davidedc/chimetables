package app.timestables;

import android.content.Context;

import app.timestables.core.Badges;

/**
 * A badge's name and description in the app's language: the strings badge_&lt;id&gt; and
 * badge_&lt;id&gt;_desc (StringsTest checks every badge has both in every language), or badge_table
 * and badge_table_desc for a table's medal.
 */
final class BadgeText {
    private BadgeText() {}

    static String title(Context c, Badges.Badge b) {
        if (b.table > 0) return c.getString(b.division ? R.string.badge_div_table : R.string.badge_table, b.table);
        return c.getString(string(c, "badge_" + b.id));
    }

    static String description(Context c, Badges.Badge b) {
        if (b.table > 0) return c.getString(b.division ? R.string.badge_div_table_desc : R.string.badge_table_desc, b.table);
        return c.getString(string(c, "badge_" + b.id + "_desc"));
    }

    private static int string(Context c, String name) {
        int id = c.getResources().getIdentifier(name, "string", c.getPackageName());
        if (id == 0) throw new IllegalStateException("no string " + name);
        return id;
    }
}
