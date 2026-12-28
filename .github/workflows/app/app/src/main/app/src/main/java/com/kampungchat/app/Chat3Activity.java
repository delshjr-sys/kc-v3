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
        SharedPreferences sp = getSharedPreferences("chat3", MODE_PRIVATE);
        myNick = sp.getString("nick", "");
        current = sp.getString("channel", "#kampung");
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

    private View appHeader() {
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(0, dp(14), 0, dp(12));
        ImageView logo = new ImageView(this);
        int logoId = getResources().getIdentifier(
            "logo", "drawable", getPackageName());
        if (logoId != 0) logo.setImageResource(logoId);
        logo.setAdjustViewBounds(true);
        GradientDrawable chip = new GradientDrawable();
        chip.setColor(Color.WHITE); chip.setCornerRadius(dp(12));
        logo.setBackground(chip);
        logo.setPadding(dp(6), dp(4), dp(6), dp(4));
        header.addView(logo,
            new LinearLayout.LayoutParams(dp(110), dp(52)));
        LinearLayout ht = new LinearLayout(this);
        ht.setOrientation(LinearLayout.VERTICAL);
        ht.setPadding(dp(12), 0, 0, 0);
        ht.addView(tv("KampungChat", 20, 0xFFFFFFFF, true));
        ht.addView(tv("\u2022 Malaysian Online Community \u2022",
            13, 0xFFBDBDBD, false));
        header.addView(ht);
        return header;
    }

    private View divider() {
        View v = new View(this);
        v.setBackgroundColor(0xFF2A2A2A);
        v.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(1)));
        return v;
    }

    private TextView footer() {
        TextView f = tv(MainActivity.FOOTER, 11, 0xFFBDBDBD, false);
        f.setGravity(Gravity.CENTER);
        f.setPadding(dp(8), dp(8), dp(8), dp(8));
        return f;
    }

    private View bottomNav() {
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setBackgroundColor(0xFF000000);
        String[] labels = {"\u2302\nHOME", "\uD83D\uDCAC\nCHAT",
            "\uD83D\uDCFB\nRADIO", "\uD83D\uDCDD\nREGISTER"};
        int[] tabs = {0, 1, 2, 3};
        for (int i = 0; i < 4; i++) {
            final int tab = tabs[i];
            Button b = new Button(this);
            b.setText(labels[i]);
            b.setTextSize(11);
            b.setTextColor(tab == 1 ? 0xFFF2A81D : 0xFFFFFFFF);
            b.setBackgroundColor(Color.TRANSPARENT);
            b.setOnClickListener(v -> {
                if (tab == 1) return;
                Intent intent = new Intent(this, MainActivity.class);
                intent.putExtra("tab", tab);
                intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                    | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                startActivity(intent);
                finish();
            });
            bar.addView(b, new LinearLayout.LayoutParams(0, dp(64), 1));
        }
        return bar;
    }

    private GradientDrawable rounded(int color, int radius,
            int strokeColor) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(color);
        gd.setCornerRadius(dp(radius));
        if (strokeColor != 0) gd.setStroke(dp(1), strokeColor);
        return gd;
    }

    private EditText field(String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setHintTextColor(0xFF5A6270);
        e.setText(value);
        e.setTextColor(0xFFFFFFFF);
        e.setTextSize(17);
        e.setSingleLine(true);
        e.setPadding(dp(16), dp(14), dp(16), dp(14));
        e.setBackground(rounded(0xFF000000, 14, 0xFF2A2A2A));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        e.setLayoutParams(lp);
        return e;
    }

    private TextView label(String s, int topMargin) {
        TextView t = tv(s, 14, 0xFFB8BDC7, true);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(topMargin);
        t.setLayoutParams(lp);
        return t;
    }

    private View spacer(float weight) {
        View v = new View(this);
        v.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, weight));
        return v;
    }

    private void showConnect() {
        SharedPreferences sp = getSharedPreferences("chat3", MODE_PRIVATE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setPadding(dp(20), 0, dp(20), 0);

        root.addView(appHeader());
        root.addView(divider());

        TextView back = tv("\u2190  ROOMS", 17, 0xFFF5A623, true);
        back.setPadding(0, dp(12), dp(40), dp(6));
        back.setOnClickListener(v -> finish());
        root.addView(back);

        root.addView(spacer(0.5f));

        TextView stay = tv("CONNECTING TO", 14, 0xFFF5A623, true);
        stay.setGravity(Gravity.CENTER);
        stay.setLetterSpacing(0.12f);
        root.addView(stay);

        TextView title = tv("CHATROOM 3", 38, 0xFFFFFFFF, true);
        title.setGravity(Gravity.CENTER);
        title.setPadding(0, dp(6), 0, dp(22));
        root.addView(title);

        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(20), dp(20), dp(20), dp(20));
        card.setBackground(rounded(0xFF111111, 20, 0xFF2A2A2A));

        card.addView(label("Nickname", 0));
        EditText nickEt = field("Enter your nick", sp.getString("nick", ""));
        card.addView(nickEt);

        card.addView(label("Channel", 18));
        EditText chanEt = field("#kampung",
            sp.getString("channel", "#kampung"));
        card.addView(chanEt);

        card.addView(label("NickServ password (optional)", 18));
        EditText passEt = field("Leave empty if not registered",
            sp.getString("pass", ""));
        passEt.setInputType(InputType.TYPE_CLASS_TEXT
            | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        card.addView(passEt);

        Button connect = new Button(this);
        connect.setText("CONNECT");
        connect.setTextColor(0xFF000000);
        connect.setTextSize(16);
        connect.setTypeface(Typeface.DEFAULT_BOLD);
        connect.setBackground(rounded(0xFFF5A623, 14, 0));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
        lp.topMargin = dp(24);
        connect.setLayoutParams(lp);
        connect.setOnClickListener(v -> {
            String nick = nickEt.getText().toString().trim()
                .replace(" ", "_");
            if (nick.isEmpty()) {
                Toast.makeText(this, "Please enter your nick",
                    Toast.LENGTH_SHORT).show();
                return;
            }
            String chan = chanEt.getText().toString().trim();
            if (chan.isEmpty()) chan = "#kampung";
            if (!chan.startsWith("#")) chan = "#" + chan;
            String pass = passEt.getText().toString();
            myNick = nick;
            current = chan;
            sp.edit().putString("nick", nick)
                .putString("channel", chan)
                .putString("pass", pass).apply();
            Intent i = new Intent(this, IrcService.class);
            i.putExtra("nick", nick);
            i.putExtra("pass", pass);
            i.putExtra("channel", chan);
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i);
            else startService(i);
            showChat();
            handler.postDelayed(this::attach, 500);
            if (!chan.equalsIgnoreCase("#kampung")) {
                String joinChan = chan;
                handler.postDelayed(() -> {
                    if (IrcService.instance != null)
                        IrcService.instance.sendRaw("JOIN " + joinChan);
                }, 3500);
            }
        });
        card.addView(connect);
        root.addView(card);

        root.addView(spacer(1f));
        root.addView(divider());
        root.addView(footer());
        root.addView(bottomNav());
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
        root.setPadding(dp(16), 0, dp(16), 0);

        root.addView(appHeader());
        root.addView(divider());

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

        statusTv = tv(IrcService.connected ? "" : "Connecting to server...",
            14, 0xFFFFB74D, false);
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
        root.addView(divider());
        root.addView(footer());
        root.addView(bottomNav());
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
                return !e.getValue().isEmpty()
                    && "~&@%".contains(e.getValue());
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
        if (hasAccess() && current.startsWith("#")) {
            items.add("Kick");
            items.add("Ban");
            items.add("Kick + Ban");
        }
        new AlertDialog.Builder(this).setTitle(nick)
            .setItems(items.toArray(new String[0]), (d, which) -> {
                if (IrcService.instance == null) return;
                switch (items.get(which)) {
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
        String s = info.replaceAll(
            "(?i)(has client certificate fingerprint)\\s*\\n\\s*"
            + "has client certificate fingerprint\\s*", "$1 ");
        s = s.replaceAll(
            "(?i)(has client certificate fingerprint)\\s+"
            + "has client certificate fingerprint\\s*", "$1 ");
        String[] lines = s.split("\n");
        List<String> out = new ArrayList<>();
        for (String raw : lines) {
            String line = raw.trim();
            if (line.isEmpty()) continue;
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
