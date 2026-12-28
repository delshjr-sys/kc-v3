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
import java.util.regex.*;

public class Chat3Activity extends Activity implements IrcService.Listener {
    private ScrollView scroll;
    private TextView chatTv, titleTv, topicTv, statusTv;
    private EditText input;
    private LinearLayout userBox;
    private FrameLayout userPanel;
    private String current = "#kampung";
    private String myNick = "";
    private boolean whoisAsInfo = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, String> hostmasks = new HashMap<>();
    private final int[] palette = {0xFF4FC3F7,0xFF81C784,0xFFFFB74D,0xFFE57373,
        0xFFBA68C8,0xFF4DB6AC,0xFFFFF176,0xFFF06292,0xFF90A4AE,0xFFAED581};

    private int dp(int v) {
        return (int)(v * getResources().getDisplayMetrics().density);
    }
    private int nickColor(String n) {
        return palette[Math.abs(n.toLowerCase().hashCode()) % palette.length];
    }

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        myNick = getSharedPreferences("chat3", MODE_PRIVATE)
            .getString("nick", "");
        if (IrcService.connected) showChat();
        else showConnect();
    }

    @Override protected void onResume() {
        super.onResume();
        if (IrcService.instance != null)
            IrcService.instance.setListener(this);
    }

    private TextView tv(String s, float size, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setText(s); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT_BOLD);
        return t;
    }

    private TextView footer() {
        TextView f = tv("Android app version 4.0 by DeL\n"
            + "\u00A9 2002-2026 KampungChat IRC Network. "
            + "All rights reserved.", 11, 0xFF7A8494, false);
        f.setGravity(Gravity.CENTER);
        f.setPadding(dp(12), dp(8), dp(12), dp(10));
        return f;
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF5A6270);
        e.setText(value);
        e.setTextColor(0xFFFFFFFF);
        e.setSingleLine(true);
        return e;
    }

    private void showConnect() {
        SharedPreferences sp = getSharedPreferences("chat3", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF1B1E24);
        root.setPadding(dp(24), dp(48), dp(24), dp(12));

        root.addView(tv("Chatroom 3", 26, 0xFFFFFFFF, true));
        TextView sub = tv("Stay connected version", 14, 0xFF9AA3B2, false);
        sub.setPadding(0, dp(4), 0, dp(28));
        root.addView(sub);

        root.addView(tv("Nickname", 13, 0xFF9AA3B2, true));
        EditText nickEt = field("Your nickname", sp.getString("nick", ""));
        root.addView(nickEt);

        TextView pwLabel = tv("NickServ password (optional)",
            13, 0xFF9AA3B2, true);
        pwLabel.setPadding(0, dp(18), 0, 0);
        root.addView(pwLabel);
        EditText passEt = field("Leave empty if not registered",
            sp.getString("pass", ""));
        passEt.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        root.addView(passEt);

        Button connect = new Button(this);
        connect.setText("Connect");
        connect.setTextColor(0xFFFFFFFF);
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(0xFF2E7D5B); gd.setCornerRadius(dp(10));
        connect.setBackground(gd);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(52));
        lp.topMargin = dp(28);
        connect.setLayoutParams(lp);
        connect.setOnClickListener(v -> {
            String nick = nickEt.getText().toString().trim()
                .replace(" ", "_");
            if (nick.isEmpty()) {
                Toast.makeText(this, "Isi nickname dulu",
                    Toast.LENGTH_SHORT).show();
                return;
            }
            String pass = passEt.getText().toString();
            myNick = nick;
            sp.edit().putString("nick", nick)
                .putString("pass", pass).apply();
            Intent i = new Intent(this, IrcService.class);
            i.putExtra("nick", nick); i.putExtra("pass", pass);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            showChat();
            handler.postDelayed(this::attach, 500);
        });
        root.addView(connect);

        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        root.addView(spacer);
        root.addView(footer());
        setContentView(root);
    }

    private void attach() {
        if (IrcService.instance != null)
            IrcService.instance.setListener(this);
        else handler.postDelayed(this::attach, 500);
    }

    private void showChat() {
        FrameLayout frame = new FrameLayout(this);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(0xFF23272F);
        header.setPadding(dp(12), dp(10), dp(8), dp(10));

        Button buffersBtn = new Button(this);
        buffersBtn.setText("\u2630");
        buffersBtn.setTextColor(0xFFFFFFFF);
        buffersBtn.setBackgroundColor(Color.TRANSPARENT);
        buffersBtn.setOnClickListener(v -> showBuffers());
        header.addView(buffersBtn);

        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titleTv = tv(current, 18, 0xFFFFFFFF, true);
        topicTv = tv("", 12, 0xFF9AA3B2, false);
        topicTv.setSingleLine(true);
        topicTv.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(titleTv); titleBox.addView(topicTv);
        header.addView(titleBox);

        Button usersBtn = new Button(this);
        usersBtn.setText("\uD83D\uDC65");
        usersBtn.setBackgroundColor(Color.TRANSPARENT);
        usersBtn.setOnClickListener(v -> toggleUsers());
        header.addView(usersBtn);
        root.addView(header);

        statusTv = tv(IrcService.connected ? "" : "Connecting...",
            12, 0xFFFFB74D, false);
        statusTv.setPadding(dp(14), dp(4), dp(14), dp(4));
        root.addView(statusTv);

        scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        chatTv = new TextView(this);
        chatTv.setTextSize(14);
        chatTv.setTextColor(0xFFE8ECF1);
        chatTv.setTypeface(Typeface.MONOSPACE);
        chatTv.setPadding(dp(10), dp(8), dp(10), dp(8));
        chatTv.setTextIsSelectable(true);
        chatTv.setCustomSelectionActionModeCallback(
            new ActionMode.Callback() {
                public boolean onCreateActionMode(ActionMode mode,
                        Menu menu) { return true; }
                public boolean onPrepareActionMode(ActionMode mode,
                        Menu menu) { return false; }
                public void onDestroyActionMode(ActionMode mode) { }
                public boolean onActionItemClicked(ActionMode mode,
                        MenuItem item) {
                    if (item.getItemId() == android.R.id.copy) {
                        int s = chatTv.getSelectionStart();
                        int e = chatTv.getSelectionEnd();
                        if (s > e) { int t = s; s = e; e = t; }
                        if (s >= 0 && e > s) {
                            String sel = chatTv.getText()
                                .subSequence(s, e).toString();
                            sel = sel.replaceAll(
                                "(?m)^\\[(\\d{2}:\\d{2}:\\d{2})\\]",
                                "$1");
                            android.content.ClipboardManager cm =
                                (android.content.ClipboardManager)
                                getSystemService(CLIPBOARD_SERVICE);
                            cm.setPrimaryClip(ClipData.newPlainText(
                                "chat", sel));
                        }
                        mode.finish();
                        return true;
                    }
                    return false;
                }
            });
        scroll.addView(chatTv);
        root.addView(scroll);

        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setBackgroundColor(0xFF23272F);
        inputRow.setPadding(dp(10), dp(6), dp(6), dp(6));
        input = new EditText(this);
        input.setHint("Message " + current);
        input.setHintTextColor(0xFF5A6270);
        input.setTextColor(0xFFFFFFFF);
        input.setSingleLine(true);
        input.setImeOptions(
            android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        input.setOnEditorActionListener((v, actionId, event) -> {
            send(); return true;
        });
        inputRow.addView(input);
        Button sendBtn = new Button(this);
        sendBtn.setText("\u27A4");
        sendBtn.setTextColor(0xFF4FC3F7);
        sendBtn.setBackgroundColor(Color.TRANSPARENT);
        sendBtn.setOnClickListener(v -> send());
        inputRow.addView(sendBtn);
        root.addView(inputRow);
        root.addView(footer());
        frame.addView(root);

        userPanel = new FrameLayout(this);
        userPanel.setBackgroundColor(0xFF23272F);
        userPanel.setLayoutParams(new FrameLayout.LayoutParams(dp(260),
            ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END));
        ScrollView us = new ScrollView(this);
        userBox = new LinearLayout(this);
        userBox.setOrientation(LinearLayout.VERTICAL);
        userBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        us.addView(userBox);
        userPanel.addView(us);
        userPanel.setVisibility(View.GONE);
        frame.addView(userPanel);

        setContentView(frame);
        updateTopic();
        rebuild();
        rebuildUsers();
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || IrcService.instance == null) return;
        input.setText("");
        if (text.startsWith("/join ")) {
            String ch = text.substring(6).trim();
            IrcService.instance.sendRaw("JOIN " + ch);
            current = ch; refreshHeader(); rebuild(); rebuildUsers();
        } else if (text.startsWith("/part")) {
            IrcService.instance.sendRaw("PART " + current);
        } else if (text.startsWith("/me ")) {
            IrcService.instance.sendRaw("PRIVMSG " + current
                + " :\u0001ACTION " + text.substring(4) + "\u0001");
        } else if (text.startsWith("/nick ")) {
            IrcService.instance.sendRaw(
                "NICK " + text.substring(6).trim());
        } else if (text.startsWith("/whois ")) {
            whoisAsInfo = false;
            IrcService.instance.sendRaw(
                "WHOIS " + text.substring(7).trim());
        } else if (text.startsWith("/msg ")) {
            String[] p = text.substring(5).split(" ", 2);
            if (p.length == 2) IrcService.instance.sendMsg(p[0], p[1]);
        } else {
            IrcService.instance.sendMsg(current, text);
        }
    }

    private String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("\u0003[0-9]{0,2}(,[0-9]{1,2})?", "")
            .replace("\u0002", "").replace("\u001F", "")
            .replace("\u001D", "").replace("\u000F", "");
    }

    private void appendColored(SpannableStringBuilder sb,
            String s, int color) {
        int start = sb.length();
        sb.append(s);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void rebuild() {
        if (chatTv == null) return;
        List<IrcService.Line> list;
        synchronized (IrcService.buffers) {
            list = new ArrayList<>(IrcService.buffers
                .getOrDefault(current, new ArrayList<>()));
        }
        SpannableStringBuilder sb = new SpannableStringBuilder();
        SimpleDateFormat fmt = new SimpleDateFormat(
            "HH:mm:ss", Locale.getDefault());
        for (IrcService.Line l : list) {
            String time = "[" + fmt.format(new Date(l.time)) + "] ";
            String body = strip(l.text);
            if (l.type.equals("join") || l.type.equals("part")
                    || l.type.equals("quit") || l.type.equals("nick")) {
                appendColored(sb, time, 0xFF7A8494);
                int c = l.type.equals("join")
                    ? 0xFF81C784 : 0xFFE57373;
                appendColored(sb, l.nick + " " + body + "\n", c);
            } else if (l.nick == null || l.nick.isEmpty()) {
                appendColored(sb, time, 0xFF7A8494);
                appendColored(sb, body + "\n", 0xFF9AA3B2);
            } else if (l.type.equals("action")) {
                appendColored(sb, time, 0xFF7A8494);
                appendColored(sb, "* " + l.nick + " " + body + "\n",
                    nickColor(l.nick));
            } else if (l.type.equals("notice")) {
                appendColored(sb, time, 0xFF7A8494);
                appendColored(sb, "-" + l.nick + "- " + body + "\n",
                    0xFFFFB74D);
            } else {
                appendColored(sb, time, 0xFF7A8494);
                appendColored(sb, "<" + l.nick + "> ",
                    nickColor(l.nick));
                appendColored(sb, body + "\n", 0xFFE8ECF1);
            }
        }
        chatTv.setText(sb);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private void refreshHeader() {
        titleTv.setText(current);
        input.setHint("Message " + current);
        updateTopic();
    }

    private void updateTopic() {
        if (topicTv != null)
            topicTv.setText(IrcService.topics.getOrDefault(current, ""));
    }

    private void toggleUsers() {
        if (userPanel.getVisibility() == View.VISIBLE)
            userPanel.setVisibility(View.GONE);
        else { rebuildUsers(); userPanel.setVisibility(View.VISIBLE); }
    }

    private void rebuildUsers() {
        if (userBox == null) return;
        userBox.removeAllViews();
        Map<String, String> m = IrcService.users.get(current);
        if (m == null) {
            userBox.addView(tv("No userlist", 14, 0xFF9AA3B2, false));
            return;
        }
        String[] prefixes = {"~", "&", "@", "%", "+", ""};
        String[] labels = {"OWNER", "ADMINS", "OPS",
            "HALF OPS", "VOICED", "USERS"};
        int[] colors = {0xFFFF8A65, 0xFFE57373, 0xFF81C784,
            0xFF4DB6AC, 0xFFFFB74D, 0xFF9AA3B2};
        for (int i = 0; i < prefixes.length; i++) {
            List<String> names = new ArrayList<>();
            for (Map.Entry<String, String> e : m.entrySet())
                if (e.getValue().equals(prefixes[i]))
                    names.add(e.getKey());
            if (names.isEmpty()) continue;
            Collections.sort(names, String.CASE_INSENSITIVE_ORDER);
            TextView head = tv(labels[i] + " - " + names.size(),
                12, colors[i], true);
            head.setPadding(0, dp(14), 0, dp(6));
            userBox.addView(head);
            for (String name : names) {
                TextView nt = tv(prefixes[i] + name,
                    15, nickColor(name), false);
                nt.setPadding(0, dp(6), 0, dp(6));
                nt.setOnClickListener(v -> userMenu(name));
                userBox.addView(nt);
            }
        }
    }

    private boolean hasAccess() {
        Map<String, String> m = IrcService.users.get(current);
        if (m == null) return false;
        for (Map.Entry<String, String> e : m.entrySet())
            if (e.getKey().equalsIgnoreCase(myNick))
                return "~&@%".contains(e.getValue())
                    && !e.getValue().isEmpty();
        return false;
    }

    private String banMask(String nick) {
        String hm = hostmasks.get(nick.toLowerCase());
        if (hm != null && hm.contains("@"))
            return "*!*@" + hm.substring(hm.indexOf('@') + 1);
        return nick + "!*@*";
    }

    private void userMenu(String nick) {
        boolean isIgnored =
            IrcService.ignored.contains(nick.toLowerCase());
        List<String> items = new ArrayList<>(Arrays.asList(
            "PM", "Whois", "Copy hostmask",
            isIgnored ? "Unignore" : "Ignore"));
        boolean access = hasAccess() && current.startsWith("#");
        if (access) {
            items.add("Kick");
            items.add("Ban");
            items.add("Kick + Ban");
        }
        new AlertDialog.Builder(this).setTitle(nick)
            .setItems(items.toArray(new String[0]), (d, which) -> {
                if (IrcService.instance == null) return;
                String pick = items.get(which);
                switch (pick) {
                    case "PM":
                        current = nick;
                        userPanel.setVisibility(View.GONE);
                        refreshHeader(); rebuild(); rebuildUsers();
                        break;
                    case "Whois":
                        whoisAsInfo = false;
                        IrcService.instance.sendRaw("WHOIS " + nick);
                        break;
                    case "Copy hostmask": {
                        String hm = hostmasks.get(nick.toLowerCase());
                        String text = hm != null
                            ? nick + "!" + hm : nick + "!*@*";
                        android.content.ClipboardManager cm =
                            (android.content.ClipboardManager)
                            getSystemService(CLIPBOARD_SERVICE);
                        cm.setPrimaryClip(ClipData.newPlainText(
                            "hostmask", text));
                        Toast.makeText(this, "Copied: " + text,
                            Toast.LENGTH_SHORT).show();
                        break;
                    }
                    case "Ignore":
                        IrcService.ignored.add(nick.toLowerCase());
                        Toast.makeText(this, nick + " ignored",
                            Toast.LENGTH_SHORT).show();
                        break;
                    case "Unignore":
                        IrcService.ignored.remove(nick.toLowerCase());
                        Toast.makeText(this, nick + " unignored",
                            Toast.LENGTH_SHORT).show();
                        break;
                    case "Kick":
                        IrcService.instance.sendRaw(
                            "KICK " + current + " " + nick);
                        break;
                    case "Ban":
                        IrcService.instance.sendRaw("MODE " + current
                            + " +b " + banMask(nick));
                        break;
                    case "Kick + Ban":
                        IrcService.instance.sendRaw("MODE " + current
                            + " +b " + banMask(nick));
                        IrcService.instance.sendRaw(
                            "KICK " + current + " " + nick);
                        break;
                }
            }).show();
    }

    private void showBuffers() {
        List<String> names = new ArrayList<>();
        names.add("#kampung");
        synchronized (IrcService.buffers) {
            for (String k : IrcService.buffers.keySet())
                if (!names.contains(k)) names.add(k);
        }
        names.add("Disconnect");
        new AlertDialog.Builder(this).setTitle("Chats")
            .setItems(names.toArray(new String[0]), (d, which) -> {
                String pick = names.get(which);
                if (pick.equals("Disconnect")) {
                    if (IrcService.instance != null)
                        IrcService.instance.disconnect();
                    IrcService.buffers.clear();
                    showConnect();
                } else {
                    current = pick;
                    refreshHeader(); rebuild(); rebuildUsers();
                }
            }).show();
    }

    private String cleanWhois(String info) {
        String[] lines = info.split("\n");
        List<String> out = new ArrayList<>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            if (i + 1 < lines.length) {
                String next = lines[i + 1].trim();
                if (line.endsWith("has client certificate fingerprint")
                        && next.contains(
                            "has client certificate fingerprint"))
                    continue;
                if (next.startsWith(line) && next.length() > line.length())
                    continue;
            }
            if (!out.isEmpty() && out.get(out.size() - 1).equals(line))
                continue;
            out.add(line);
        }
        return TextUtils.join("\n", out);
    }

    @Override public void onLine(IrcService.Line l) {
        runOnUiThread(() -> {
            if (l.nick != null && l.text != null) {
                Matcher mt = Pattern.compile(
                    "([A-Za-z0-9_.\\-]+@[A-Za-z0-9_.\\-]+)")
                    .matcher(l.text);
                if (mt.find())
                    hostmasks.put(l.nick.toLowerCase(), mt.group(1));
            }
            if (chatTv == null) return;
            if (l.target.equals(current)) rebuild();
            else if (!l.target.startsWith("#"))
                Toast.makeText(this, "PM from " + l.nick,
                    Toast.LENGTH_SHORT).show();
        });
    }
    @Override public void onUsers(String ch) {
        runOnUiThread(() -> { if (ch.equals(current)) rebuildUsers(); });
    }
    @Override public void onTopic(String ch, String topic) {
        runOnUiThread(() -> { if (ch.equals(current)) updateTopic(); });
    }
    @Override public void onStatus(String s) {
        runOnUiThread(() -> {
            if (statusTv != null) statusTv.setText(s);
        });
    }
    @Override public void onWhois(String nick, String info) {
        runOnUiThread(() -> {
            String clean = cleanWhois(info);
            new AlertDialog.Builder(this)
                .setTitle((whoisAsInfo ? "Info: " : "Whois: ") + nick)
                .setMessage(clean.isEmpty() ? "No info" : clean)
                .setPositiveButton("OK", null).show();
        });
    }
}
