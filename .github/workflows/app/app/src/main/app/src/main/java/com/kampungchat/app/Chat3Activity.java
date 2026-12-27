package com.kampungchat.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;

public class Chat3Activity extends Activity implements IrcService.Listener {
    private LinearLayout msgBox, userBox;
    private ScrollView scroll;
    private TextView titleTv, topicTv, statusTv;
    private EditText input;
    private FrameLayout userPanel;
    private String current = "#kampung";
    private boolean whoisAsInfo = false;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final int[] palette = {0xFF4FC3F7,0xFF81C784,0xFFFFB74D,0xFFE57373,
        0xFFBA68C8,0xFF4DB6AC,0xFFFFF176,0xFFF06292,0xFF90A4AE,0xFFAED581};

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

    private void showConnect() {
        SharedPreferences sp = getSharedPreferences("chat3", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF1B1E24);
        root.setPadding(dp(24), dp(48), dp(24), dp(24));

        root.addView(tv("Chatroom 3", 26, 0xFFFFFFFF, true));
        TextView sub = tv("Stay connected version", 14, 0xFF9AA3B2, false);
        sub.setPadding(0, dp(4), 0, dp(28));
        root.addView(sub);

        root.addView(tv("Nickname", 13, 0xFF9AA3B2, true));
        EditText nickEt = new EditText(this);
        nickEt.setText(sp.getString("nick", ""));
        nickEt.setTextColor(0xFFFFFFFF);
        nickEt.setHint("Your nickname");
        nickEt.setHintTextColor(0xFF5A6270);
        nickEt.setSingleLine(true);
        root.addView(nickEt);

        TextView pwLabel = tv("NickServ password (optional)", 13, 0xFF9AA3B2, true);
        pwLabel.setPadding(0, dp(18), 0, 0);
        root.addView(pwLabel);
        EditText passEt = new EditText(this);
        passEt.setText(sp.getString("pass", ""));
        passEt.setTextColor(0xFFFFFFFF);
        passEt.setHint("Leave empty if not registered");
        passEt.setHintTextColor(0xFF5A6270);
        passEt.setSingleLine(true);
        passEt.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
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
            String nick = nickEt.getText().toString().trim().replace(" ", "_");
            if (nick.isEmpty()) { Toast.makeText(this, "Isi nickname dulu", Toast.LENGTH_SHORT).show(); return; }
            String pass = passEt.getText().toString();
            sp.edit().putString("nick", nick).putString("pass", pass).apply();
            Intent i = new Intent(this, IrcService.class);
            i.putExtra("nick", nick); i.putExtra("pass", pass);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            showChat();
            handler.postDelayed(this::attach, 500);
        });
        root.addView(connect);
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
        root.setBackgroundColor(0xFF1B1E24);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(0xFF23272F);
        header.setPadding(dp(12), dp(10), dp(8), dp(10));

        Button buffersBtn = new Button(this);
        buffersBtn.setText("☰"); buffersBtn.setTextColor(0xFFFFFFFF);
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
        topicTv.setEllipsize(android.text.TextUtils.TruncateAt.END);
        titleBox.addView(titleTv); titleBox.addView(topicTv);
        header.addView(titleBox);

        Button usersBtn = new Button(this);
        usersBtn.setText("👥"); usersBtn.setBackgroundColor(Color.TRANSPARENT);
        usersBtn.setOnClickListener(v -> toggleUsers());
        header.addView(usersBtn);
        root.addView(header);

        statusTv = tv(IrcService.connected ? "" : "Connecting...", 12, 0xFFFFB74D, false);
        statusTv.setPadding(dp(14), dp(4), dp(14), dp(4));
        root.addView(statusTv);

        scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        msgBox = new LinearLayout(this);
        msgBox.setOrientation(LinearLayout.VERTICAL);
        msgBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        scroll.addView(msgBox);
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
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEND);
        input.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        input.setOnEditorActionListener((v, actionId, event) -> { send(); return true; });
        inputRow.addView(input);
        Button sendBtn = new Button(this);
        sendBtn.setText("➤"); sendBtn.setTextColor(0xFF4FC3F7);
        sendBtn.setBackgroundColor(Color.TRANSPARENT);
        sendBtn.setOnClickListener(v -> send());
        inputRow.addView(sendBtn);
        root.addView(inputRow);
        frame.addView(root);

        userPanel = new FrameLayout(this);
        userPanel.setBackgroundColor(0xFF23272F);
        FrameLayout.LayoutParams up = new FrameLayout.LayoutParams(dp(260),
            ViewGroup.LayoutParams.MATCH_PARENT, Gravity.END);
        userPanel.setLayoutParams(up);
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
            current = ch; refreshHeader(); rebuild();
        } else if (text.startsWith("/me ")) {
            IrcService.instance.sendRaw("PRIVMSG " + current + " :\u0001ACTION "
                + text.substring(4) + "\u0001");
        } else if (text.startsWith("/nick ")) {
            IrcService.instance.sendRaw("NICK " + text.substring(6).trim());
        } else if (text.startsWith("/whois ")) {
            whoisAsInfo = false;
            IrcService.instance.sendRaw("WHOIS " + text.substring(7).trim());
        } else if (text.startsWith("/msg ")) {
            String[] p = text.substring(5).split(" ", 2);
            if (p.length == 2) IrcService.instance.sendMsg(p[0], p[1]);
        } else {
            IrcService.instance.sendMsg(current, text);
        }
    }

    private String strip(String s) {
        return s.replaceAll("\u0003[0-9]{0,2}(,[0-9]{1,2})?", "")
                .replace("\u0002", "").replace("\u001F", "").replace("\u000F", "");
    }

    private View lineView(IrcService.Line l) {
        String time = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date(l.time));
        if (l.type.equals("join") || l.type.equals("part") || l.type.equals("quit")
                || l.type.equals("nick")) {
            String arrow = l.type.equals("join") ? "→ " : l.type.equals("nick") ? "• " : "← ";
            TextView t = tv(arrow + l.nick + " " + strip(l.text) + "   " + time,
                12, 0xFF7A8494, false);
            t.setPadding(dp(6), dp(3), dp(6), dp(3));
            return t;
        }
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(dp(2), dp(5), dp(2), dp(5));

        TextView avatar = tv(l.nick.isEmpty() ? "?" :
            l.nick.substring(0, 1).toUpperCase(), 15, 0xFF1B1E24, true);
        avatar.setGravity(Gravity.CENTER);
        GradientDrawable gd = new GradientDrawable();
        gd.setShape(GradientDrawable.OVAL);
        gd.setColor(nickColor(l.nick));
        avatar.setBackground(gd);
        avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(34), dp(34)));
        row.addView(avatar);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(10), 0, 0, 0);
        col.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        LinearLayout nameRow = new LinearLayout(this);
        nameRow.setOrientation(LinearLayout.HORIZONTAL);
        TextView name = tv(l.nick, 14, nickColor(l.nick), true);
        name.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        nameRow.addView(name);
        nameRow.addView(tv(time, 11, 0xFF5A6270, false));
        col.addView(nameRow);
        String body = l.type.equals("action") ? "* " + l.nick + " " + strip(l.text)
            : strip(l.text);
        TextView msg = tv(body, 15, l.type.equals("notice") ? 0xFFFFB74D : 0xFFE8ECF1, false);
        col.addView(msg);
        row.addView(col);
        return row;
    }

    private void rebuild() {
        if (msgBox == null) return;
        msgBox.removeAllViews();
        List<IrcService.Line> list;
        synchronized (IrcService.buffers) {
            list = new ArrayList<>(IrcService.buffers.getOrDefault(current, new ArrayList<>()));
        }
        for (IrcService.Line l : list) msgBox.addView(lineView(l));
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
        if (userPanel.getVisibility() == View.VISIBLE) userPanel.setVisibility(View.GONE);
        else { rebuildUsers(); userPanel.setVisibility(View.VISIBLE); }
    }

    private void rebuildUsers() {
        if (userBox == null) return;
        userBox.removeAllViews();
        Map<String, String> m = IrcService.users.get(current);
        if (m == null) { userBox.addView(tv("No userlist", 14, 0xFF9AA3B2, false)); return; }
        String[] prefixes = {"~", "&", "@", "%", "+", ""};
        String[] labels = {"OWNER", "ADMINS", "OPS", "HALF OPS", "VOICED", "USERS"};
        int[] colors = {0xFFFF8A65, 0xFFE57373, 0xFF81C784, 0xFF4DB6AC, 0xFFFFB74D, 0xFF9AA3B2};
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
                LinearLayout row = new LinearLayout(this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(0, dp(5), 0, dp(5));
                TextView avatar = tv(name.substring(0, 1).toUpperCase(), 13, 0xFF1B1E24, true);
                avatar.setGravity(Gravity.CENTER);
                GradientDrawable gd = new GradientDrawable();
                gd.setShape(GradientDrawable.OVAL);
                gd.setColor(nickColor(name));
                avatar.setBackground(gd);
                avatar.setLayoutParams(new LinearLayout.LayoutParams(dp(30), dp(30)));
                row.addView(avatar);
                TextView nt = tv("  " + prefixes[i] + name, 15, 0xFFE8ECF1, false);
                row.addView(nt);
                row.setOnClickListener(v -> userMenu(name));
                userBox.addView(row);
            }
        }
    }

    private void userMenu(String nick) {
        boolean isIgnored = IrcService.ignored.contains(nick.toLowerCase());
        String[] items = {"PM", "Whois", "Info", isIgnored ? "Unignore" : "Ignore"};
        new AlertDialog.Builder(this).setTitle(nick)
            .setItems(items, (d, which) -> {
                if (IrcService.instance == null) return;
                switch (which) {
                    case 0:
                        current = nick; userPanel.setVisibility(View.GONE);
                        refreshHeader(); rebuild();
                        break;
                    case 1:
                        whoisAsInfo = false;
                        IrcService.instance.sendRaw("WHOIS " + nick);
                        break;
                    case 2:
                        whoisAsInfo = true;
                        IrcService.instance.sendRaw("WHOIS " + nick);
                        break;
                    case 3:
                        if (isIgnored) IrcService.ignored.remove(nick.toLowerCase());
                        else IrcService.ignored.add(nick.toLowerCase());
                        Toast.makeText(this, nick + (isIgnored ? " unignored" : " ignored"),
                            Toast.LENGTH_SHORT).show();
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
                    if (IrcService.instance != null) IrcService.instance.disconnect();
                    IrcService.buffers.clear();
                    showConnect();
                } else {
                    current = pick; refreshHeader(); rebuild(); rebuildUsers();
                }
            }).show();
    }

    @Override public void onLine(IrcService.Line l) {
        runOnUiThread(() -> {
            if (msgBox == null) return;
            if (l.target.equals(current)) {
                msgBox.addView(lineView(l));
                scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
            } else if (!l.target.startsWith("#")) {
                Toast.makeText(this, "PM from " + l.nick, Toast.LENGTH_SHORT).show();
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
        runOnUiThread(() -> new AlertDialog.Builder(this)
            .setTitle((whoisAsInfo ? "Info: " : "Whois: ") + nick)
            .setMessage(info.trim().isEmpty() ? "No info" : info.trim())
            .setPositiveButton("OK", null).show());
    }
}
