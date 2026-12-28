package com.kampungchat.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.text.style.ForegroundColorSpan;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Chat3Activity extends Activity implements IrcService.Listener {
    private LinearLayout msgBox, userBox, drawerBox, suggestBox;
    private ScrollView scroll;
    private HorizontalScrollView suggestScroll;
    private TextView titleTv, topicTv, statusTv;
    private EditText input;
    private FrameLayout userPanel, drawerPanel;
    private String current = "#kampung";
    private boolean whoisAsInfo = false;
    private boolean stickBottom = true;
    private final Map<String, Integer> unread = new HashMap<>();
    private final List<IrcService.Line> pending = new ArrayList<>();
    private boolean flushScheduled = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int[] palette = {0xFF4FC3F7,0xFF81C784,0xFFFFB74D,0xFFE57373,
        0xFFBA68C8,0xFF4DB6AC,0xFFFFF176,0xFFF06292,0xFF90A4AE,0xFFAED581};
    static final int BLACK = 0xFF0A0A0A, CARD = 0xFF171717, GOLD = 0xFFF2A81D,
        GREY = 0xFFBDBDBD, LINE = 0xFF2A2A2A;

    private int dp(int v) { return (int)(v * getResources().getDisplayMetrics().density); }
    private int nickColor(String n) { return palette[Math.abs(n.toLowerCase().hashCode()) % palette.length]; }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        if (IrcService.connected) showChat();
        else showConnect();
    }

    @Override protected void onResume() {
        super.onResume();
        if (IrcService.instance != null) IrcService.instance.setListener(this);
    }

    private TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private GradientDrawable cardBg() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(CARD); g.setCornerRadius(dp(18)); g.setStroke(dp(1), LINE);
        return g;
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setText(value);
        e.setTextColor(0xFFFFFFFF);
        e.setHint(hint);
        e.setHintTextColor(0xFF5A6270);
        e.setSingleLine(true);
        GradientDrawable g = new GradientDrawable();
        g.setColor(0xFF101010); g.setCornerRadius(dp(12)); g.setStroke(dp(1), LINE);
        e.setBackground(g);
        e.setPadding(dp(14), dp(12), dp(14), dp(12));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(6); lp.bottomMargin = dp(16);
        e.setLayoutParams(lp);
        return e;
    }

    private void showConnect() {
        SharedPreferences sp = getSharedPreferences("chat3", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BLACK);

        Button back = new Button(this);
        back.setText("←  Rooms");
        back.setTextColor(GOLD);
        back.setTextSize(16);
        back.setBackgroundColor(Color.TRANSPARENT);
        back.setGravity(Gravity.LEFT | Gravity.CENTER_VERTICAL);
        back.setPadding(dp(16), dp(14), dp(16), dp(10));
        back.setOnClickListener(v -> finish());
        root.addView(back, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView sv = new ScrollView(this);
        sv.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout center = new LinearLayout(this);
        center.setOrientation(LinearLayout.VERTICAL);
        center.setGravity(Gravity.CENTER);
        center.setPadding(dp(20), dp(18), dp(20), dp(18));
        center.setMinimumHeight(getResources().getDisplayMetrics().heightPixels - dp(140));

        TextView label = tv("STAY CONNECTED", 12, GOLD, true);
        label.setLetterSpacing(0.12f);
        label.setGravity(Gravity.CENTER);
        center.addView(label);
        TextView title = tv("CHATROOM 3", 34, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(8), 0, dp(18));
        center.addView(title);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(cardBg());
        card.setPadding(dp(20), dp(20), dp(20), dp(8));
        card.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        card.addView(tv("Nickname", 13, GREY, true));
        EditText nickEt = field("Enter your nick", sp.getString("nick", ""));
        card.addView(nickEt);

        card.addView(tv("Channel", 13, GREY, true));
        EditText chanEt = field("#kampung", sp.getString("channel", "#kampung"));
        card.addView(chanEt);

        card.addView(tv("NickServ password (optional)", 13, GREY, true));
        EditText passEt = field("Leave empty if not registered", sp.getString("pass", ""));
        passEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(passEt);

        Button connect = new Button(this);
        connect.setText("Connect");
        connect.setTextSize(17);
        connect.setTextColor(Color.BLACK);
        connect.setTypeface(Typeface.DEFAULT_BOLD);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(GOLD); gd.setCornerRadius(dp(14));
        connect.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(6); lp.bottomMargin = dp(14);
        connect.setLayoutParams(lp);
        connect.setOnClickListener(v -> {
            String nick = nickEt.getText().toString().trim().replace(" ", "_");
            if (nick.isEmpty()) { Toast.makeText(this, "Isi nickname dulu", Toast.LENGTH_SHORT).show(); return; }
            String chan = chanEt.getText().toString().trim();
            if (chan.isEmpty()) chan = "#kampung";
            if (!chan.startsWith("#")) chan = "#" + chan;
            String pass = passEt.getText().toString();
            sp.edit().putString("nick", nick).putString("pass", pass)
                .putString("channel", chan).apply();
            current = chan;
            Intent i = new Intent(this, IrcService.class);
            i.putExtra("nick", nick); i.putExtra("pass", pass); i.putExtra("channel", chan);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            showChat();
            handler.postDelayed(this::attach, 500);
        });
        card.addView(connect);
        center.addView(card);
        sv.addView(center);
        root.addView(sv);
        setContentView(root);
    }

    private void attach() {
        if (IrcService.instance != null) IrcService.instance.setListener(this);
        else handler.postDelayed(this::attach, 500);
    }

    private void showChat() {
        FrameLayout frame = new FrameLayout(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BLACK);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(CARD);
        header.setPadding(dp(8), dp(8), dp(8), dp(8));

        Button buffersBtn = new Button(this);
        buffersBtn.setText("☰"); buffersBtn.setTextColor(0xFFFFFFFF); buffersBtn.setTextSize(20);
        buffersBtn.setBackgroundColor(Color.TRANSPARENT);
        buffersBtn.setOnClickListener(v -> toggleDrawer());
        header.addView(buffersBtn, new LinearLayout.LayoutParams(dp(52), dp(48)));

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titleTv = tv(displayName(current), 18, 0xFFFFFFFF, true);
        topicTv = tv("", 12, GREY, false);
        topicTv.setSingleLine(true);
        topicTv.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(titleTv); titleBox.addView(topicTv);
        titleBox.setOnClickListener(v -> showTopicFull());
        header.addView(titleBox);

        Button usersBtn = new Button(this);
        usersBtn.setText("👥"); usersBtn.setTextSize(18);
        usersBtn.setBackgroundColor(Color.TRANSPARENT);
        usersBtn.setOnClickListener(v -> toggleUsers());
        header.addView(usersBtn, new LinearLayout.LayoutParams(dp(52), dp(48)));
        root.addView(header);

        statusTv = tv(IrcService.connected ? "" : "Connecting...", 12, GOLD, false);
        statusTv.setPadding(dp(14), dp(4), dp(14), dp(4));
        root.addView(statusTv);

        scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(8), dp(8), dp(8), dp(8));
        scroll.addView(msgBox);
        scroll.getViewTreeObserver().addOnScrollChangedListener(() -> {
            View child = scroll.getChildAt(0);
            if (child == null) return;
            int bottom = child.getHeight() - scroll.getHeight() - scroll.getScrollY();
            stickBottom = bottom < dp(80);
        });
        root.addView(scroll);

        suggestScroll = new HorizontalScrollView(this);
        suggestScroll.setBackgroundColor(CARD);
        suggestScroll.setVisibility(View.GONE);
        suggestBox = new LinearLayout(this);
        suggestBox.setOrientation(LinearLayout.HORIZONTAL);
        suggestBox.setPadding(dp(8), dp(6), dp(8), dp(6));
        suggestScroll.addView(suggestBox);
        root.addView(suggestScroll);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setBackgroundColor(CARD);
        inputRow.setPadding(dp(10), dp(6), dp(6), dp(6));
        input = new EditText(this);
        input.setHint("Message " + displayName(current));
        input.setHintTextColor(0xFF5A6270);
        input.setTextColor(0xFFFFFFFF);
        input.setSingleLine(true);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        input.setOnEditorActionListener((v, actionId, event) -> { send(); return true; });
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) {}
            public void afterTextChanged(Editable s) { updateSuggestions(s.toString()); }
        });
        inputRow.addView(input);
        Button sendBtn = new Button(this);
        sendBtn.setText("➤"); sendBtn.setTextColor(GOLD); sendBtn.setTextSize(20);
        sendBtn.setBackgroundColor(Color.TRANSPARENT);
        sendBtn.setOnClickListener(v -> send());
        inputRow.addView(sendBtn);
        root.addView(inputRow);
        frame.addView(root);

        drawerPanel = sidePanel(Gravity.START);
        ScrollView ds = new ScrollView(this);
        drawerBox = new LinearLayout(this);
        drawerBox.setOrientation(LinearLayout.VERTICAL);
        drawerBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        ds.addView(drawerBox);
        drawerPanel.addView(ds);
        frame.addView(drawerPanel);

        userPanel = sidePanel(Gravity.END);
        ScrollView us = new ScrollView(this);
        userBox = new LinearLayout(this);
        userBox.setOrientation(LinearLayout.VERTICAL);
        userBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        us.addView(userBox);
        userPanel.addView(us);
        frame.addView(userPanel);

        setContentView(frame);
        updateTopic();
        rebuild();
        rebuildUsers();
        rebuildDrawer();
    }

    private void updateSuggestions(String text) {
        if (suggestBox == null) return;
        int at = text.lastIndexOf('@');
        if (at < 0 || (at > 0 && text.charAt(at - 1) != ' ')) {
            suggestScroll.setVisibility(View.GONE);
            return;
        }
        String partial = text.substring(at + 1);
        if (partial.contains(" ") || partial.contains(":")) {
            suggestScroll.setVisibility(View.GONE);
            return;
        }
        Map<String, String> m = IrcService.users.get(current);
        if (m == null) { suggestScroll.setVisibility(View.GONE); return; }
        List<String> matches = new ArrayList<>();
        for (String name : m.keySet())
            if (name.toLowerCase().startsWith(partial.toLowerCase())
                    && !name.equalsIgnoreCase(IrcService.myNick))
                matches.add(name);
        Collections.sort(matches, String.CASE_INSENSITIVE_ORDER);
        if (matches.isEmpty()) { suggestScroll.setVisibility(View.GONE); return; }
        suggestBox.removeAllViews();
        for (String name : matches) {
            TextView chip = tv(name, 14, nickColor(name), true);
            chip.setPadding(dp(14), dp(8), dp(14), dp(8));
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFF232323); bg.setCornerRadius(dp(16));
            bg.setStroke(dp(1), LINE);
            chip.setBackground(bg);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(8);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                String cur = input.getText().toString();
                int a = cur.lastIndexOf('@');
                if (a < 0) return;
                String replaced = cur.substring(0, a) + name + ": ";
                input.setText(replaced);
                input.setSelection(replaced.length());
                suggestScroll.setVisibility(View.GONE);
            });
            suggestBox.addView(chip);
        }
        suggestScroll.setVisibility(View.VISIBLE);
    }

    private void showTopicFull() {
        String topic = IrcService.topics.getOrDefault(current, "");
        String modes = IrcService.chanModes.getOrDefault(current, "");
        String body = (modes.isEmpty() ? "" : "Modes: " + modes + "\n\n")
            + (topic.isEmpty() ? "No topic set" : topic);
        new AlertDialog.Builder(this)
            .setTitle(displayName(current))
            .setMessage(body)
            .setPositiveButton("OK", null).show();
    }

    private FrameLayout sidePanel(int gravity) {
        FrameLayout p = new FrameLayout(this);
        p.setBackgroundColor(CARD);
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(dp(260),
            ViewGroup.LayoutParams.MATCH_PARENT, gravity);
        lp.topMargin = dp(64);
        p.setLayoutParams(lp);
        p.setVisibility(View.GONE);
        return p;
    }

    private String displayName(String target) {
        return target.equals(IrcService.STATUS) ? "KampungChat" : target;
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || IrcService.instance == null) return;
        input.setText("");
        suggestScroll.setVisibility(View.GONE);
        stickBottom = true;
        if (text.startsWith("/join ")) {
            String ch = text.substring(6).trim();
            if (!ch.startsWith("#")) ch = "#" + ch;
            IrcService.instance.sendRaw("JOIN " + ch);
            current = ch; refreshHeader(); rebuild(); rebuildDrawer();
        } else if (text.startsWith("/part")) {
            String ch = text.length() > 6 ? text.substring(6).trim() : current;
            if (ch.startsWith("#")) closeBuffer(ch);
        } else if (text.startsWith("/me ")) {
            if (!current.equals(IrcService.STATUS))
                IrcService.instance.sendRaw("PRIVMSG " + current + " :\u0001ACTION "
                    + text.substring(4) + "\u0001");
        } else if (text.startsWith("/nick ")) {
            IrcService.instance.sendRaw("NICK " + text.substring(6).trim());
        } else if (text.startsWith("/whois ")) {
            String n = text.substring(7).trim();
            whoisAsInfo = false;
            IrcService.instance.sendRaw("WHOIS " + n + " " + n);
        } else if (text.startsWith("/msg ")) {
            String[] p = text.substring(5).split(" ", 2);
            if (p.length == 2) IrcService.instance.sendMsg(p[0], p[1]);
        } else if (text.startsWith("/")) {
            IrcService.instance.sendRaw(text.substring(1));
        } else if (!current.equals(IrcService.STATUS)) {
            IrcService.instance.sendMsg(current, text);
        }
    }

    private View lineView(IrcService.Line l) {
        if (l.type.equals("motd")) {
            TextView t = new TextView(this);
            t.setText(IrcService.stripCodes(l.text));
            t.setTextSize(12);
            t.setTextColor(0xFFE8ECF1);
            t.setTypeface(Typeface.MONOSPACE);
            t.setGravity(Gravity.CENTER);
            t.setPadding(dp(2), dp(1), dp(2), dp(1));
            return t;
        }
        String time = "[" + new SimpleDateFormat("HH:mm:ss", Locale.getDefault())
            .format(new Date(l.time)) + "] ";
        String body = IrcService.stripCodes(l.text);
        boolean highlight = (l.type.equals("msg") || l.type.equals("action"))
            && !l.nick.equalsIgnoreCase(IrcService.myNick)
            && !IrcService.myNick.isEmpty()
            && body.toLowerCase().contains(IrcService.myNick.toLowerCase());
        SpannableStringBuilder sb = new SpannableStringBuilder();
        sb.append(time);
        sb.setSpan(new ForegroundColorSpan(0xFF7A8494), 0, time.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        int nickStart = sb.length();
        String prefix = "";
        Map<String, String> m = IrcService.users.get(l.target);
        if (m != null && m.containsKey(l.nick)) prefix = m.get(l.nick);

        int bodyColor = highlight ? GOLD : 0xFFE8ECF1;
        switch (l.type) {
            case "join":
                sb.append("* ").append(l.nick).append(body);
                bodyColor = 0xFF81C784;
                break;
            case "part": case "quit":
                sb.append("* ").append(l.nick).append(" ").append(body);
                bodyColor = 0xFFE57373;
                break;
            case "kick": case "ban":
                sb.append("*** ").append(l.nick).append(" ").append(body);
                bodyColor = 0xFFFF5252;
                break;
            case "nick":
                sb.append("* ").append(l.nick).append(" ").append(body);
                bodyColor = 0xFF9AA3B2;
                break;
            case "mode":
                sb.append("*** ").append(l.nick).append(" ").append(body);
                bodyColor = 0xFF9AA3B2;
                break;
            case "action":
                sb.append("* ").append(prefix).append(l.nick).append(" ").append(body);
                if (!highlight) bodyColor = 0xFFBA68C8;
                break;
            case "notice":
                if (l.target.equals(IrcService.STATUS)) sb.append("*** ").append(body);
                else sb.append("-").append(l.nick).append("- ").append(body);
                bodyColor = GOLD;
                break;
            default:
                sb.append("<").append(prefix).append(l.nick).append("> ").append(body);
                break;
        }
        sb.setSpan(new ForegroundColorSpan(bodyColor), nickStart, sb.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (l.type.equals("msg") || l.type.equals("action")) {
            int nameEnd = nickStart + (l.type.equals("msg") ? 1 : 2)
                + prefix.length() + l.nick.length() + (l.type.equals("msg") ? 1 : 0);
            if (nameEnd <= sb.length())
                sb.setSpan(new ForegroundColorSpan(nickColor(l.nick)), nickStart, nameEnd,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        TextView t = new TextView(this);
        t.setText(sb);
        t.setTextSize(14);
        t.setTypeface(Typeface.MONOSPACE);
        t.setPadding(dp(4), dp(3), dp(4), dp(3));
        if (highlight) t.setBackgroundColor(0xFF3A2E0A);
        if (l.type.equals("kick") || l.type.equals("ban"))
            t.setTypeface(Typeface.MONOSPACE, Typeface.BOLD);
        return t;
    }

    private void rebuild() {
        if (msgBox == null) return;
        msgBox.removeAllViews();
        pending.clear();
        List<IrcService.Line> list;
        synchronized (IrcService.buffers) {
            list = new ArrayList<>(IrcService.buffers.getOrDefault(current, new ArrayList<>()));
        }
        for (IrcService.Line l : list) msgBox.addView(lineView(l));
        stickBottom = true;
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void refreshHeader() {
        titleTv.setText(displayName(current));
        input.setHint("Message " + displayName(current));
        updateTopic();
    }

    private void updateTopic() {
        if (topicTv == null) return;
        String modes = IrcService.chanModes.getOrDefault(current, "");
        String topic = IrcService.topics.getOrDefault(current, "");
        topicTv.setText(modes.isEmpty() ? topic : "Modes: " + modes
            + (topic.isEmpty() ? "" : "  •  " + topic));
    }

    private void toggleUsers() {
        if (userPanel.getVisibility() == View.VISIBLE) userPanel.setVisibility(View.GONE);
        else {
            drawerPanel.setVisibility(View.GONE);
            rebuildUsers();
            userPanel.setVisibility(View.VISIBLE);
        }
    }

    private void toggleDrawer() {
        if (drawerPanel.getVisibility() == View.VISIBLE) drawerPanel.setVisibility(View.GONE);
        else {
            userPanel.setVisibility(View.GONE);
            rebuildDrawer();
            drawerPanel.setVisibility(View.VISIBLE);
        }
    }

    private void switchTo(String target) {
        current = target;
        unread.remove(target);
        drawerPanel.setVisibility(View.GONE);
        refreshHeader(); rebuild(); rebuildUsers(); rebuildDrawer();
    }

    private void closeBuffer(String target) {
        if (target.startsWith("#") && IrcService.instance != null)
            IrcService.instance.sendRaw("PART " + target + " :KampungChat Android");
        synchronized (IrcService.buffers) { IrcService.buffers.remove(target); }
        IrcService.users.remove(target);
        IrcService.topics.remove(target);
        IrcService.chanModes.remove(target);
        unread.remove(target);
        if (current.equals(target)) {
            current = IrcService.STATUS;
            refreshHeader(); rebuild(); rebuildUsers();
        }
        rebuildDrawer();
    }

    private void rebuildDrawer() {
        if (drawerBox == null) return;
        drawerBox.removeAllViews();
        List<String> chans = new ArrayList<>(), pms = new ArrayList<>();
        synchronized (IrcService.buffers) {
            for (String k : IrcService.buffers.keySet()) {
                if (k.equals(IrcService.STATUS)) continue;
                if (k.startsWith("#")) chans.add(k); else pms.add(k);
            }
        }
        if (!chans.contains("#kampung")) chans.add(0, "#kampung");
        drawerBox.addView(drawerItem("KampungChat", IrcService.STATUS, true));
        TextView h1 = tv("ROOMS", 12, GOLD, true);
        h1.setLetterSpacing(0.12f); h1.setPadding(0, dp(18), 0, dp(4));
        drawerBox.addView(h1);
        for (String ch : chans) drawerBox.addView(drawerItem(ch, ch, false));
        if (!pms.isEmpty()) {
            TextView h2 = tv("PRIVATE", 12, GOLD, true);
            h2.setLetterSpacing(0.12f); h2.setPadding(0, dp(18), 0, dp(4));
            drawerBox.addView(h2);
            for (String pm : pms) drawerBox.addView(drawerItem(pm, pm, false));
        }
        TextView disc = tv("Disconnect", 15, 0xFFE57373, false);
        disc.setPadding(dp(6), dp(22), dp(6), dp(10));
        disc.setOnClickListener(v -> {
            if (IrcService.instance != null) IrcService.instance.disconnect();
            synchronized (IrcService.buffers) { IrcService.buffers.clear(); }
            showConnect();
        });
        drawerBox.addView(disc);
    }

    private View drawerItem(String label, String target, boolean bold) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        TextView t = tv(label, 16, target.equals(current) ? GOLD : 0xFFFFFFFF,
            bold || target.equals(current));
        t.setPadding(dp(6), dp(10), dp(6), dp(10));
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        t.setOnClickListener(v -> switchTo(target));
        row.addView(t);
        int count = unread.getOrDefault(target, 0);
        if (count > 0) {
            TextView badge = tv(String.valueOf(count), 12, 0xFFFFFFFF, true);
            badge.setGravity(Gravity.CENTER);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(0xFFC62828); bg.setCornerRadius(dp(10));
            badge.setBackground(bg);
            badge.setPadding(dp(8), dp(2), dp(8), dp(2));
            row.addView(badge);
        }
        if (!target.equals(IrcService.STATUS)) {
            TextView x = tv("✕", 16, GREY, false);
            x.setPadding(dp(12), dp(10), dp(6), dp(10));
            x.setOnClickListener(v -> closeBuffer(target));
            row.addView(x);
        }
        return row;
    }

    private void rebuildUsers() {
        if (userBox == null) return;
        userBox.removeAllViews();
        Map<String, String> m = IrcService.users.get(current);
        if (m == null) { userBox.addView(tv("No userlist", 14, GREY, false)); return; }
        String[] prefixes = {"~", "&", "@", "%", "+", ""};
        String[] labels = {"OWNER", "ADMINS", "OPS", "HALF OPS", "VOICED", "USERS"};
        int[] colors = {0xFFFF8A65, 0xFFE57373, 0xFF81C784, 0xFF4DB6AC, GOLD, GREY};
        for (int i = 0; i < prefixes.length; i++) {
            List<String> names = new ArrayList<>();
            for (Map.Entry<String, String> e : m.entrySet())
                if (e.getValue().equals(prefixes[i])) names.add(e.getKey());
            if (names.isEmpty()) continue;
            Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
            TextView head = tv(labels[i] + " — " + names.size(), 12, colors[i], true);
            head.setPadding(0, dp(14), 0, dp(6));
            userBox.addView(head);
            for (String name : names) {
                TextView nt = tv(prefixes[i] + name, 15, nickColor(name), false);
                nt.setTypeface(Typeface.MONOSPACE);
                nt.setPadding(dp(4), dp(7), dp(4), dp(7));
                nt.setOnClickListener(v -> userMenu(name));
                userBox.addView(nt);
            }
        }
    }

    private void userMenu(String nick) {
        Map<String, String> m = IrcService.users.get(current);
        String myPrefix = m != null ? m.getOrDefault(IrcService.myNick, "") : "";
        boolean hasAccess = !myPrefix.isEmpty() && "~&@%".contains(myPrefix)
            && current.startsWith("#");
        boolean isIgnored = IrcService.ignored.contains(nick.toLowerCase());
        List<String> items = new ArrayList<>(Arrays.asList(
            "PM", "Whois", "Copy hostmask", isIgnored ? "Unignore" : "Ignore"));
        if (hasAccess) { items.add("Kick"); items.add("Ban"); items.add("Kick + Ban"); }
        new AlertDialog.Builder(this).setTitle(nick)
            .setItems(items.toArray(new String[0]), (d, which) -> {
                if (IrcService.instance == null) return;
                String pick = items.get(which);
                switch (pick) {
                    case "PM":
                        userPanel.setVisibility(View.GONE);
                        switchTo(nick);
                        break;
                    case "Whois":
                        whoisAsInfo = false;
                        IrcService.instance.sendRaw("WHOIS " + nick + " " + nick);
                        break;
                    case "Copy hostmask": {
                        String mask = IrcService.masks.get(nick.toLowerCase());
                        if (mask == null) {
                            Toast.makeText(this, "Hostmask belum ada, whois dulu",
                                Toast.LENGTH_SHORT).show();
                        } else {
                                android.content.ClipboardManager cm =
                                (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(ClipData.newPlainText("hostmask",
                                nick + "!" + mask));
                            Toast.makeText(this, "Copied: " + nick + "!" + mask,
                                Toast.LENGTH_SHORT).show();
                        }
                        break;
                    }
                    case "Ignore": case "Unignore":
                        if (isIgnored) IrcService.ignored.remove(nick.toLowerCase());
                        else IrcService.ignored.add(nick.toLowerCase());
                        Toast.makeText(this, nick + (isIgnored ? " unignored" : " ignored"),
                            Toast.LENGTH_SHORT).show();
                        break;
                    case "Kick":
                        IrcService.instance.sendRaw("KICK " + current + " " + nick
                            + " :KampungChat Android");
                        break;
                    case "Ban": case "Kick + Ban": {
                        String mask = IrcService.masks.get(nick.toLowerCase());
                        String host = mask != null && mask.contains("@")
                            ? mask.substring(mask.indexOf('@') + 1) : "*";
                        IrcService.instance.sendRaw("MODE " + current + " +b *!*@" + host);
                        if (pick.equals("Kick + Ban"))
                            IrcService.instance.sendRaw("KICK " + current + " " + nick
                                + " :Banned");
                        break;
                    }
                }
            }).show();
    }

    @Override public void onLine(IrcService.Line l) {
        runOnUiThread(() -> {
            if (msgBox == null) return;
            if (l.target.equals(current)) {
                pending.add(l);
                if (!flushScheduled) {
                    flushScheduled = true;
                    handler.postDelayed(() -> {
                        flushScheduled = false;
                        for (IrcService.Line p : pending) msgBox.addView(lineView(p));
                        pending.clear();
                        while (msgBox.getChildCount() > 200) msgBox.removeViewAt(0);
                        if (stickBottom)
                            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                    }, 300);
                }
            } else if (l.type.equals("msg") || l.type.equals("notice")) {
                unread.put(l.target, unread.getOrDefault(l.target, 0) + 1);
                if (drawerPanel != null && drawerPanel.getVisibility() == View.VISIBLE)
                    rebuildDrawer();
            }
        });
    }
    @Override public void onUsers(String ch) {
        runOnUiThread(() -> { if (ch.equals(current)) rebuildUsers(); });
    }
    @Override public void onTopic(String ch, String topic) {
        runOnUiThread(() -> { if (ch.equals(current)) updateTopic(); });
    }
    @Override public void onStatus(String s) {
        runOnUiThread(() -> { if (statusTv != null) statusTv.setText(s); });
    }
    @Override public void onWhois(String nick, String info) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            new AlertDialog.Builder(this)
                .setTitle((whoisAsInfo ? "Info: " : "Whois: ") + nick)
                .setMessage(info.trim().isEmpty() ? "No info" : info.trim())
                .setPositiveButton("OK", null).show();
        });
    }
}
