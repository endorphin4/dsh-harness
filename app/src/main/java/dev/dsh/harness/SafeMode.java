package dev.dsh.harness;

import android.content.Context;

import java.io.File;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * 安全模式：连续启动失败 3 次后，把 {@code profiles/web} 挪走、从载荷重建一份最小配置再试一次。
 *
 * <p>目标是「先让引擎活过来」——引擎起不来的时候 agent 也不存在，没人能诊断。
 * 所以这里不尝试修配置，只把可疑的旧配置整份保留（{@code web.broken-<时间戳>}），
 * 用载荷里的干净副本顶上；用户可以在失败页点「恢复上次配置」把旧配置认回来。
 */
final class SafeMode {
    private static final String COUNTER = "boot-failures.txt";
    private static final String MARKER = "safe-mode.txt";
    /** 连续失败到这个次数就自动降级。 */
    private static final int LIMIT = 3;

    private SafeMode() { }

    private static File profileDir(Context ctx) {
        return new File(Rootfs.dir(ctx), "home/.dsh/profiles/web");
    }

    private static File profilesDir(Context ctx) {
        return new File(Rootfs.dir(ctx), "home/.dsh/profiles");
    }

    /** 当前连续失败次数。 */
    static int failures(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), COUNTER);
            if (!f.isFile()) return 0;
            String s = new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8").trim();
            return Math.max(0, Integer.parseInt(s));
        } catch (Throwable e) {
            return 0;
        }
    }

    /** 启动成功：连续失败计数清零。 */
    static void success(Context ctx) {
        try {
            new File(ctx.getFilesDir(), COUNTER).delete();
        } catch (Throwable ignored) {
        }
    }

    /** 启动失败：计数 +1，返回累计值。 */
    static int failure(Context ctx, String why) {
        int n = failures(ctx) + 1;
        try {
            java.nio.file.Files.write(new File(ctx.getFilesDir(), COUNTER).toPath(),
                    String.valueOf(n).getBytes("UTF-8"));
        } catch (Throwable ignored) {
        }
        Life.note(ctx, "启动失败第 " + n + " 次：" + why);
        return n;
    }

    static boolean inSafeMode(Context ctx) {
        return new File(ctx.getFilesDir(), MARKER).isFile();
    }

    /** 上次进入安全模式的时间/原因/备份名，供失败页展示；没进过返回 null。 */
    static String markerText(Context ctx) {
        try {
            File f = new File(ctx.getFilesDir(), MARKER);
            if (!f.isFile()) return null;
            return new String(java.nio.file.Files.readAllBytes(f.toPath()), "UTF-8").trim();
        } catch (Throwable e) {
            return null;
        }
    }

    /**
     * 进入安全模式：旧 profile 改名保留，再从载荷重建一份干净的。返回给用户看的一句话。
     */
    static String enter(Context ctx, String why) {
        File web = profileDir(ctx);
        String ts = new SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(new Date());
        String moved = null;
        try {
            if (web.isDirectory()) {
                File keep = new File(profilesDir(ctx), "web.broken-" + ts);
                if (web.renameTo(keep)) {
                    moved = keep.getName();
                } else {
                    return "进入安全模式失败：现有配置挪不开（可能被占用）";
                }
            }
        } catch (Throwable e) {
            return "进入安全模式失败：" + e;
        }
        String rebuilt = Rootfs.ensureProfile(ctx);
        try {
            String info = "time=" + ts + "\nwhy=" + why + "\nbroken=" + (moved == null ? "(无)" : moved);
            java.nio.file.Files.write(new File(ctx.getFilesDir(), MARKER).toPath(),
                    info.getBytes("UTF-8"));
        } catch (Throwable ignored) {
        }
        Life.note(ctx, "进入安全模式（" + why + "）：保留 " + (moved == null ? "无旧配置" : moved) + "；" + rebuilt);
        return "已进入安全模式，旧配置保留为 " + (moved == null ? "（无）" : moved);
    }

    /** 恢复上一次的 profile：当前 web 挪开，把最近的 web.broken-* 认回来。 */
    static String restore(Context ctx) {
        File dir = profilesDir(ctx);
        File[] keep = dir.listFiles((d, n) -> n.startsWith("web.broken-"));
        if (keep == null || keep.length == 0) return "没有可恢复的旧配置";
        java.util.Arrays.sort(keep, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        File web = profileDir(ctx);
        File aside = new File(dir, "web.failed-" + System.currentTimeMillis());
        try {
            if (web.isDirectory() && !web.renameTo(aside)) return "恢复失败：当前配置挪不开";
            if (!keep[0].renameTo(web)) {
                if (aside.isDirectory()) aside.renameTo(web);
                return "恢复失败：旧配置挪不回来";
            }
            Backup.deleteTree(aside);
        } catch (Throwable e) {
            return "恢复失败：" + e;
        }
        new File(ctx.getFilesDir(), MARKER).delete();
        success(ctx);
        Life.note(ctx, "已恢复旧配置 " + keep[0].getName());
        return "已恢复上次配置（" + keep[0].getName() + "）";
    }
}
