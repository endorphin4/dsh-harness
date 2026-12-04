package dev.dsh.harness;

import android.app.Activity;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.widget.FrameLayout;

/**
 * 冷启动动画：全屏 WebView 放 assets/boot.html，逐行敲启动日志，引擎就绪后点亮鲸鱼、
 * 扫光、擦除，最后通知外壳撤掉这一层。
 *
 * 与旧 Splash 的分工：Splash 是原生开屏（鱼 + 光晕 + 进度条），BootScreen 覆盖在它上面，
 * 交付前把 Splash 设为 GONE，避免两层同时画。
 */
final class BootScreen {
    interface Listener { void onBootFinished(); void onBootReveal(); }

    private final Activity act;
    private final FrameLayout layer;
    private final WebView web;
    private final Listener listener;
    private boolean readySent;
    private boolean finished;
    private boolean dismissed;

    BootScreen(Activity act, Listener listener, String html) {
        this.act = act;
        this.listener = listener;

        layer = new FrameLayout(act);
        layer.setBackgroundColor(0xFFFBFBF8);

        web = new WebView(act);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setSupportZoom(false);
        web.setBackgroundColor(0xFFFBFBF8);
        web.setVerticalScrollBarEnabled(false);
        web.setHorizontalScrollBarEnabled(false);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.addJavascriptInterface(new Bridge(), "AndroidBoot");
        // 把页面里的报错带进 engine.log，白屏时才有据可查
        web.setWebChromeClient(new android.webkit.WebChromeClient() {
            @Override public boolean onConsoleMessage(android.webkit.ConsoleMessage cm) {
                Life.note(act, "boot js: " + cm.message() + " @" + cm.lineNumber());
                return true;
            }
        });
        web.setWebViewClient(new android.webkit.WebViewClient() {
            @Override public void onReceivedError(android.webkit.WebView v, android.webkit.WebResourceRequest req,
                                                  android.webkit.WebResourceError err) {
                Life.note(act, "boot 资源失败: " + req.getUrl() + " " + err.getDescription());
            }
            @Override public void onPageFinished(android.webkit.WebView v, String url) {
                Life.note(act, "boot 页面就绪");
            }
            @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, android.webkit.WebResourceRequest req) {
                return handleScheme(req.getUrl() == null ? "" : req.getUrl().toString());
            }
            @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView v, String url) {
                return handleScheme(url == null ? "" : url);
            }
        });
        layer.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        web.loadDataWithBaseURL("http://127.0.0.1/", html == null ? "<html><body></body></html>" : html,
                "text/html", "utf-8", null);
        // 兜底：JS 挂了/动画没走完，也不能把用户卡在启动页
        layer.postDelayed(this::forceFinish, 20000);
    }

    ViewGroup view() { return layer; }

    /** 引擎 HTTP 已通：告诉页面可以收尾了。页面可能还没跑完 JS，所以重试几次。 */
    /** 引擎起来（HTTP 就绪）：放行页面里停在 engine 行的光标。 */
    void engineUp() {
        Life.note(act, "boot 引擎就绪，放行页面");
        for (int i = 0; i <= 8; i++) layer.postDelayed(() -> eval("window.Boot&&window.Boot.engine()"), 250L * i);
    }

    void engineReady() {
        // 页面能加载完，说明引擎一定起来了；这里兜底放行 engine 行，
        // 否则「引擎早就绪、但 boot 覆盖层是之后才创建」时，engineUp() 会被丢掉。
        engineUp();
        readySent = true;
        pingReady(0);
        pollPhase(0);
    }

    private void pingReady(final int attempt) {
        if (finished || attempt > 12) return;
        eval("window.Boot && window.Boot.ready()");
        layer.postDelayed(() -> pingReady(attempt + 1), 800);
    }

    /**
     * 主通道：轮询页面里的阶段标记（1 打字 / 2 敲完 / 3 起飞 / 4 结束）。
     * 不依赖 JS 桥，也不用 URL scheme 导航（导航会打断页面动画）。
     */
    private boolean revealed;
    private void pollPhase(final int attempt) {
        if (finished || attempt > 120) return;
        try {
            web.evaluateJavascript("(window.__phase||0)+''", v -> {
                if (finished || v == null) return;
                String t = v.replace("\"", "").trim();
                int p;
                try { p = Integer.parseInt(t); } catch (Throwable e) { return; }
                if (p >= 3 && !revealed) {
                    revealed = true;
                    act.runOnUiThread(() -> {
                        try { layer.setBackgroundColor(0x00000000); web.setBackgroundColor(0x00000000); } catch (Throwable ignored) {}
                        if (listener != null) listener.onBootReveal();
                    });
                }
                if (p >= 4) onFinished();
            });
        } catch (Throwable ignored) {}
        layer.postDelayed(() -> pollPhase(attempt + 1), 120);
    }

    private void eval(final String js) {
        act.runOnUiThread(() -> {
            try { web.evaluateJavascript(js, null); } catch (Throwable ignored) {}
        });
    }

    /** 页面用 dshboot://done 回话（不依赖 JS 桥，桥在某些 WebView 上不可用）。 */
    private boolean handleScheme(String url) {
        if (!url.startsWith("dshboot://")) return false;
        String cmd = url.substring("dshboot://".length());
        int slash = cmd.indexOf('/');
        if (slash > 0) cmd = cmd.substring(0, slash);
        Life.note(act, "boot 回调: " + cmd);
        if ("reveal".equals(cmd)) {
            // 鲸鱼开始飞之前：把启动层变透明，让底下的应用先露出来
            act.runOnUiThread(() -> {
                try { layer.setBackgroundColor(0x00000000); web.setBackgroundColor(0x00000000); } catch (Throwable ignored) {}
                if (listener != null) listener.onBootReveal();
            });
        } else if ("finished".equals(cmd)) {
            onFinished();
        }
        return true;
    }

    private void forceFinish() {
        if (finished) return;
        Life.note(act, "启动动画超时（引擎未就绪或页面未回报），直接进入主界面");
        onFinished();
    }

    private void onFinished() {
        layer.removeCallbacks(this::forceFinish);
        if (finished) return;
        finished = true;
        act.runOnUiThread(() -> {
            if (listener != null) listener.onBootFinished();
        });
    }

    void dismiss() {
        if (dismissed) return;
        dismissed = true;
        act.runOnUiThread(() -> {
            // 缩一下再淡出，避免"啪"地切走
            try {
                layer.animate().alpha(0f).scaleX(0.985f).scaleY(0.985f).translationY(-12f)
                        .setDuration(220).withEndAction(() -> {
                            try { layer.removeView(web); web.destroy(); } catch (Throwable ignored) {}
                            try {
                                ViewGroup parent = (ViewGroup) layer.getParent();
                                if (parent != null) parent.removeView(layer);
                            } catch (Throwable ignored) {}
                        }).start();
            } catch (Throwable e) {
                try { layer.removeView(web); web.destroy(); } catch (Throwable ignored) {}
            }
        });
    }

    final class Bridge {
        @JavascriptInterface public void typed() {
            Life.note(act, "启动日志敲完，等待引擎就绪");
        }
        @JavascriptInterface public void finished() { onFinished(); }
    }
}
