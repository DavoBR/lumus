package dev.davobr.lumus;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.provider.Settings;

import java.util.Arrays;
import java.util.List;

/**
 * "Replace the stock Home": an in-app switch that turns on the stock_home_redirect mechanism of HomeKeyService
 * (the stock launcher's home screen is sent back here), plus a status text with the adb commands that disable or
 * restore the stock launcher, which only the shell can do.
 */
final class StockHome {
    static final String PREF_KEY = "replace_stock_home";
    private static final List<String> KNOWN = Arrays.asList(
            "com.google.android.apps.tv.launcherx", "com.google.android.tvlauncher");
    private static final List<String> NOT_A_LAUNCHER = Arrays.asList(
            "com.android.tv.settings", "com.google.android.tungsten.setupwraith", "com.android.settings");

    private StockHome() {
    }

    static boolean enabled(Context ctx) {
        return ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).getBoolean(PREF_KEY, false);
    }

    static void setEnabled(Context ctx, boolean on) {
        ctx.getSharedPreferences(Config.SETTINGS_NAME, Context.MODE_PRIVATE).edit().putBoolean(PREF_KEY, on).apply();
        HomeKeyService.reloadConfig();
    }

    /** The stock launcher's package (disabled ones included), or "" when there is none. */
    static String detect(Context ctx) {
        Intent home = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME);
        List<ResolveInfo> all = ctx.getPackageManager().queryIntentActivities(home, PackageManager.MATCH_DISABLED_COMPONENTS);
        for (String known : KNOWN) {
            for (ResolveInfo ri : all) if (known.equals(ri.activityInfo.packageName)) return known;
        }
        for (ResolveInfo ri : all) {
            String pkg = ri.activityInfo.packageName;
            if (!pkg.equals(ctx.getPackageName()) && !NOT_A_LAUNCHER.contains(pkg)) return pkg;
        }
        return "";
    }

    static boolean accessibilityOn(Context ctx) {
        String list = Settings.Secure.getString(ctx.getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (list == null) return false;
        String flat = new ComponentName(ctx, HomeKeyService.class).flattenToString();
        String shortName = new ComponentName(ctx, HomeKeyService.class).flattenToShortString();
        return list.contains(flat) || list.contains(shortName);
    }

    static String stockEnabledText(Context ctx, String pkg) {
        if (pkg.isEmpty()) return ctx.getString(R.string.stock_home_none);
        try {
            ApplicationInfo info = ctx.getPackageManager().getApplicationInfo(pkg, 0);
            return pkg + " - " + ctx.getString(info.enabled ? R.string.stock_home_active : R.string.stock_home_disabled);
        } catch (PackageManager.NameNotFoundException e) {
            return pkg + " - ?";
        }
    }

    static String currentHome(Context ctx) {
        ResolveInfo home = ctx.getPackageManager().resolveActivity(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY);
        return home == null ? "?" : home.activityInfo.packageName;
    }

    static String report(Context ctx) {
        String pkg = detect(ctx);
        String me = ctx.getPackageName();
        StringBuilder sb = new StringBuilder();
        sb.append(ctx.getString(R.string.stock_home_report_home, currentHome(ctx))).append('\n');
        sb.append(ctx.getString(R.string.stock_home_report_stock, stockEnabledText(ctx, pkg))).append('\n');
        sb.append(ctx.getString(R.string.stock_home_report_redirect,
                ctx.getString(enabled(ctx) ? R.string.on : R.string.off))).append('\n');
        sb.append(ctx.getString(R.string.stock_home_report_access,
                ctx.getString(accessibilityOn(ctx) ? R.string.on : R.string.off))).append("\n\n");
        sb.append(ctx.getString(R.string.stock_home_adb_access)).append('\n')
          .append("adb shell settings put secure enabled_accessibility_services ").append(me).append("/.HomeKeyService\n")
          .append("adb shell settings put secure accessibility_enabled 1\n\n");
        if (!pkg.isEmpty()) {
            sb.append(ctx.getString(R.string.stock_home_adb_disable)).append('\n')
              .append("adb shell pm disable-user --user 0 ").append(pkg).append("\n\n")
              .append(ctx.getString(R.string.stock_home_adb_restore)).append('\n')
              .append("adb shell pm enable ").append(pkg).append('\n')
              .append("adb shell cmd package set-home-activity --user 0 ").append(pkg).append("/.home.HomeActivity\n\n");
        }
        sb.append(ctx.getString(R.string.stock_home_warning));
        return sb.toString();
    }
}
