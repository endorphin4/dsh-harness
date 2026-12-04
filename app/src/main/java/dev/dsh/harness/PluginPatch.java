package dev.dsh.harness;

import android.content.Context;

import java.io.File;

/**
 * 运行时补丁：@openviking/dsh-memory-plugin 的 mcp-env.mjs 直接拿 process.execPath 当 command。
 * 在 Android 上引擎是用 /system/bin/linker64 拉起的 node，execPath 就是 linker64，
 * 于是它去加载 mcp-proxy.mjs 时报 "bad ELF magic"，并且每 4–8 秒重试一次，拖慢启动。
 * 真正的 node 在 process.argv0，这里把 args 改成 [argv0, PROXY_PATH]。
 *
 * 插件升级会覆盖这个文件，所以每次启动都幂等检查一遍。
 */
final class PluginPatch {
    private PluginPatch() { }

    static String apply(Context ctx) {
        File f = new File(Rootfs.dir(ctx),
                "home/.dsh/profiles/web/node_modules/@openviking/dsh-memory-plugin/mcp-env.mjs");
        if (!f.isFile()) return "mcp-env: 未安装，跳过";
        String s;
        try {
            s = new String(java.nio.file.Files.readAllBytes(f.toPath()), java.nio.charset.StandardCharsets.UTF_8);
        } catch (Throwable e) {
            return "mcp-env: 读取失败 " + e;
        }
        if (s.contains("process.argv0") && s.contains("android")) return "mcp-env: 已是补丁版";
        String patched = s.replace(
                "args: [PROXY_PATH],",
                "args: (process.platform === \"android\" ? [process.argv0, PROXY_PATH] : [PROXY_PATH]),");
        if (patched.equals(s)) {
            patched = s.replace(
                    "args:[PROXY_PATH],",
                    "args: (process.platform === \"android\" ? [process.argv0, PROXY_PATH] : [PROXY_PATH]),");
        }
        if (patched.equals(s)) return "mcp-env: 未找到 args 行，跳过";
        try {
            java.nio.file.Files.write(f.toPath(), patched.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return "mcp-env: 已重打补丁";
        } catch (Throwable e) {
            return "mcp-env: 写入失败 " + e;
        }
    }
}
