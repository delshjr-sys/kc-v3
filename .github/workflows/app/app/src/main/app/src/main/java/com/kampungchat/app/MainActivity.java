package com.kampungchat.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {
    public static final String FOOTER =
        "Android app version 4.0 by DeL\n"
        + "© 2002-2026 KampungChat IRC Network. All rights reserved.";

    static final int BLACK = Color.parseColor("#0A0A0A");
    static final int CARD = Color.parseColor("#171717");
    static final int GOLD = Color.parseColor("#F2A81D");
    static final int GREY = Color.parseColor("#BDBDBD");
    static final int LINE = Color.parseColor("#2A2A2A");

    HorizontalScrollView pager;
    Button[] nav = new Button[4];
    View[] pages = new View[4];
    WebView chatWeb, radioWeb, registerWeb;
    LinearLayout chatChooser;
    int current = 0;
    final Handler handler = new Handler(Looper.getMainLooper());
    Runnable snapTask;

    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    int pageWidth() { return getResources().getDisplayMetrics().widthPixels; }

    GradientDrawable cardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD); g.setCornerRadius(dp(18));
        g.setStroke(dp(1), LINE);
        return g;
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BLACK);

        // Header with logo
        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(16), dp(14), dp(16), dp(12));
        ImageView logo = new ImageView(this);
        int logoId = getResources().getIdentifier("logo", "drawable", getPackageName());
        if (logoId != 0) logo.setImageResource(logoId);
        logo.setAdjustViewBounds(true);
        GradientDrawable chip = new GradientDrawable();
        chip.setColor(Color.WHITE); chip.setCornerRadius(dp(12));
        logo.setBackground(chip); logo.setPadding(dp(6), dp(4), dp(6), dp(4));
        header.addView(logo, new LinearLayout.LayoutParams(dp(110), dp(52)));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(dp(12), 0, 0, 0);
        ht.addView(text("KampungChat", 20, Color.WHITE, true));
        ht.addView(text("• Malaysian Online Community •", 13, GREY, false));
        header.addView(ht);
        root.addView(header);
        root.addView(divider());

        pager = new HorizontalScrollView(this);
        pager.setHorizontalScrollBarEnabled(false);
        pager.setFillViewport(true);
        LinearLayout strip = new LinearLayout(this);
        strip.setOrientation(LinearLayout.HORIZONTAL);
        pages[0] = makeHome(); pages[1] = makeChat();
        pages[2] = makeRadio(); pages[3] = makeRegister();
        for (View p : pages)
            strip.addView(p, new LinearLayout.LayoutParams(
                pageWidth(), LinearLayout.LayoutParams.MATCH_PARENT));
        pager.addView(strip, new HorizontalScrollView.LayoutParams(
            pageWidth() * 4, HorizontalScrollView.LayoutParams.MATCH_PARENT));
        pager.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            if (snapTask != null) handler.removeCallbacks(snapTask);
            snapTask = () -> {
                int idx = Math.round((float) pager.getScrollX() / pageWidth());
                if (idx < 0) idx = 0;
                if (idx > 3) idx = 3;
                current = idx;
                for (int i = 0; i < 4; i++)
                    nav[i].setTextColor(i == idx ? GOLD : Color.WHITE);
                pager.smoothScrollTo(idx * pageWidth(), 0);
            };
            handler.postDelayed(snapTask, 120);
        });
        root.addView(pager, new LinearLayout.LayoutParams(-1, 0, 1));

        // Footer above navigation, all tabs
        TextView footer = text(FOOTER, 11, GREY, false);
        footer.setGravity(Gravity.CENTER);
        footer.setPadding(dp(8), dp(8), dp(8), dp(8));
        root.addView(divider());
        root.addView(footer);

        LinearLayout bar = new LinearLayout(this);
        bar.setBackgroundColor(Color.BLACK);
        String[] labels = {"⌂\nHOME", "💬\nCHAT", "📻\nRADIO", "📝\nREGISTER"};
        for (int i = 0; i < 4; i++) {
            final int idx = i;
            nav[i] = new Button(this);
            nav[i].setText(labels[i]); nav[i].setTextSize(11);
            nav[i].setBackgroundColor(Color.TRANSPARENT);
            nav[i].setOnClickListener(v -> show(idx));
            bar.addView(nav[i], new LinearLayout.LayoutParams(0, dp(64), 1));
        }
        root.addView(bar);
        setContentView(root);
        int start = getIntent().getIntExtra("tab", 0);
        pager.post(() -> show(start));
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        show(intent.getIntExtra("tab", 0));
    }

    View divider() { View v = new View(this); v.setBackgroundColor(LINE); v.setLayoutParams(new LinearLayout.LayoutParams(-1, dp(1))); return v; }

    void show(int idx) {
        if (idx < 0 || idx > 3) idx = 0;
        current = idx;
        for (int i = 0; i < 4; i++)
            nav[i].setTextColor(i == idx ? GOLD : Color.WHITE);
        if (pager != null) pager.smoothScrollTo(idx * pageWidth(), 0);
    }

    TextView text(String s, int size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        return t;
    }

    LinearLayout card() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setBackground(cardBg());
        l.setPadding(dp(18), dp(14), dp(18), dp(14));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(0, dp(6), 0, dp(6));
        l.setLayoutParams(p);
        return l;
    }

    void fill(LinearLayout l, float weight) {
        LinearLayout.LayoutParams p =
            new LinearLayout.LayoutParams(-1, 0, weight);
        p.setMargins(0, dp(6), 0, dp(6));
        l.setLayoutParams(p);
    }

    TextView label(String s) { TextView t = text(s, 12, GOLD, true); t.setLetterSpacing(0.12f); return t; }

    View makeHome() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(10));

        l.addView(label("WELCOME"));
        TextView sub = text("A warm, nostalgic Malaysian community space bringing together real-time kampung chatting and live community radio streaming in one lightweight mobile app.", 15, GREY, false);
        sub.setPadding(0, dp(8), 0, dp(10)); l.addView(sub);

        Button chat = new Button(this);
        chat.setText("💬 Chatroom");
        chat.setTextSize(16); chat.setTextColor(Color.BLACK); chat.setTypeface(null, Typeface.BOLD);
        GradientDrawable gb = new GradientDrawable(); gb.setColor(GOLD); gb.setCornerRadius(dp(14));
        chat.setBackground(gb);
        chat.setOnClickListener(v -> show(1));
        l.addView(chat, new LinearLayout.LayoutParams(-1, dp(54)));

        LinearLayout rules = card();
        rules.addView(label("COMMUNITY RULES"));
        String[] r = {
            "Respect every member - keep the kampung spirit friendly, polite, and welcoming.",
            "No spam, scams, hate speech, or unauthorized promotional links.",
            "Protect your privacy - avoid sharing personal info, phone numbers or passwords in public chat.",
            "Enjoy the radio while you chat! Use headphones for the best experience."
        };
        for (int i = 0; i < r.length; i++) {
            TextView t = text((i + 1) + " " + r[i], 14, Color.WHITE, false);
            t.setPadding(0, dp(12), 0, 0); rules.addView(t);
        }
        fill(rules, 1);
        l.addView(rules);

        LinearLayout info = card();
        info.setGravity(Gravity.CENTER_VERTICAL);
        info.addView(label("VISIT OFFICIAL WEBSITE"));
        TextView it = text("kampungchat.org", 20, Color.WHITE, true);
        it.setPadding(0, dp(6), 0, 0); info.addView(it);
        info.setOnClickListener(v -> startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse("https://www.kampungchat.org"))));
        fill(info, 0.35f);
        l.addView(info);

        return l;
    }

    WebView makeWeb(String url) {
        WebView w = new WebView(this);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true); s.setUseWideViewPort(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        w.setWebViewClient(new WebViewClient());
        w.setWebChromeClient(new WebChromeClient());
        if (url != null) w.loadUrl(url);
        return w;
    }

    View makeChat() {
        FrameLayout f = new FrameLayout(this);
        chatChooser = new LinearLayout(this);
        chatChooser.setOrientation(LinearLayout.VERTICAL);
        chatChooser.setPadding(dp(16), dp(14), dp(16), dp(10));
        chatChooser.addView(label("COMMUNITY CHAT"));
        chatChooser.addView(text("Choose a room", 30, Color.WHITE, true));
        TextView sub = text("Join a real-time conversation in any official KampungChat room. Keep personal details out of public chat.", 15, GREY, false);
        sub.setPadding(0, dp(8), 0, dp(6)); chatChooser.addView(sub);
        chatChooser.addView(roomCard("CHATROOM 1", "Enter the first official room", "https://kampungchat.org/chatroom-1/"));
        chatChooser.addView(roomCard("CHATROOM 2", "Enter the second official room", "https://kampungchat.org/chatroom-2/"));

        LinearLayout c3 = card();
        c3.setGravity(Gravity.CENTER_VERTICAL);
        c3.addView(label("OTHER OPTIONAL ROOM"));
        TextView c3t = text("CHATROOM 3", 25, Color.WHITE, true);
        c3t.setPadding(0, dp(6), 0, 0); c3.addView(c3t);
        TextView c3d = text("Native version, stays online when you switch apps →", 14, GREY, false);
        c3d.setPadding(0, dp(6), 0, 0); c3.addView(c3d);
        c3.setOnClickListener(v -> startActivity(new Intent(this, Chat3Activity.class)));
        fill(c3, 1);
        chatChooser.addView(c3);
        f.addView(chatChooser, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout webBox = new LinearLayout(this);
        webBox.setOrientation(LinearLayout.VERTICAL);
        webBox.setVisibility(View.GONE);
        Button back = new Button(this);
        back.setText("← Rooms"); back.setTextColor(GOLD); back.setBackgroundColor(Color.TRANSPARENT);
        back.setGravity(Gravity.LEFT);
        webBox.addView(back);
        chatWeb = makeWeb(null);
        webBox.addView(chatWeb, new LinearLayout.LayoutParams(-1, 0, 1));
        f.addView(webBox, new FrameLayout.LayoutParams(-1, -1));
        back.setOnClickListener(v -> {
            webBox.setVisibility(View.GONE);
            chatChooser.setVisibility(View.VISIBLE);
            chatWeb.loadUrl("about:blank");
            stopKeepAlive();
        });
        f.setTag(new Object[]{chatChooser, webBox});
        return f;
    }

    View roomCard(String title, String desc, String url) {
        LinearLayout c = card();
        c.setGravity(Gravity.CENTER_VERTICAL);
        c.addView(label("OFFICIAL ROOM"));
        TextView t = text(title, 25, Color.WHITE, true);
        t.setPadding(0, dp(6), 0, 0); c.addView(t);
        TextView d = text(desc + " →", 14, GREY, false);
        d.setPadding(0, dp(6), 0, 0); c.addView(d);
        fill(c, 1);
        c.setOnClickListener(v -> {
            Object[] tag = (Object[]) ((View) c.getParent().getParent()).getTag();
            ((View) tag[0]).setVisibility(View.GONE);
            ((View) tag[1]).setVisibility(View.VISIBLE);
            chatWeb.loadUrl(url);
            startKeepAlive();
        });
        return c;
    }

    View makeRadio() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(16), dp(14), dp(16), dp(10));
        l.addView(label("LIVE RADIO"));
        l.addView(text("KCFM Official Radio", 30, Color.WHITE, true));
        TextView sub = text("Listen to the official KampungChat radio stream.", 15, GREY, false);
        sub.setPadding(0, dp(8), 0, dp(6)); l.addView(sub);
        LinearLayout c = card();
        c.addView(label("OFFICIAL SERVICE"));
        TextView t = text("stream.kcfm.org", 20, Color.WHITE, true);
        t.setPadding(0, dp(6), 0, dp(10)); c.addView(t);
        radioWeb = makeWeb("https://stream.kcfm.org");
        c.addView(radioWeb, new LinearLayout.LayoutParams(-1, 0, 1));
        fill(c, 1);
        l.addView(c);
        return l;
    }

    View makeRegister() {
        registerWeb = makeWeb("https://login.kampungchat.org/register");
        WebSettings s = registerWeb.getSettings();
        s.setSupportZoom(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);
        return registerWeb;
    }

    void startKeepAlive() {
        Intent svc = new Intent(this, KeepAliveService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(svc);
        else startService(svc);
    }

    void stopKeepAlive() {
        stopService(new Intent(this, KeepAliveService.class));
    }

    @Override protected void onDestroy() {
        stopKeepAlive();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (current == 3 && registerWeb.canGoBack()) { registerWeb.goBack(); return; }
        if (current == 1 && chatWeb.canGoBack()) { chatWeb.goBack(); return; }
        super.onBackPressed();
    }
}
