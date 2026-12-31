package com.kampungchat.app;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.text.style.*;
import android.view.*;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.regex.*;

public class Chat3Activity extends Activity implements IrcService.Listener {
    private ScrollView scroll;
    private TextView chatTv, titleTv, topicTv, statusTv, mentionDot;
    private EditText input;
    private LinearLayout userBox, bufferBox, selectBar, suggestBar;
    private TextView selectTv;
    private FrameLayout userPanel, bufferPanel;
    private Button usersBtn, menuBtn;
    private AlertDialog topicDlg;
    private String current = "#kampung";
    private String myNick = "";
    private boolean whoisAsInfo = false;
    private boolean stickBottom = true;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, String> hostmasks = new HashMap<>();
    private final Set<String> mentionBuffers = new HashSet<>();
    private final List<int[]> lineRanges = new ArrayList<>();
    private final List<String> lineCopies = new ArrayList<>();
    private final Set<Integer> selectedLines = new HashSet<>();
    private float touchX, touchY, downX, downY;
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

    private FrameLayout sidePanel(boolean left) {
        FrameLayout panel = new FrameLayout(this);
        panel.setBackgroundColor(0xFF23272F);
        panel.setElevation(dp(8));
        FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
            dp(150), ViewGroup.LayoutParams.MATCH_PARENT,
            left ? Gravity.START : Gravity.END);
        lp.topMargin = dp(44);
        panel.setLayoutParams(lp);
        panel.setVisibility(View.GONE);
        return panel;
    }

    private void showChat() {
        getWindow().setSoftInputMode(
            WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(0xFF000000);
        root.setPadding(dp(6), 0, dp(6), 0);
        root.addView(appHeader());
        root.addView(divider());
        TextView back = tv("\u2190  ROOMS", 13, 0xFFF5A623, true);
        back.setPadding(0, dp(6), dp(40), dp(4));
        back.setOnClickListener(v -> {
            Intent intent = new Intent(this, MainActivity.class);
            intent.putExtra("tab", 1);
            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            startActivity(intent);
            finish();
        });
        root.addView(back);
        FrameLayout chatFrame = new FrameLayout(this);
        chatFrame.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        LinearLayout chatCol = new LinearLayout(this);
        chatCol.setOrientation(LinearLayout.VERTICAL);
        chatCol.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setBackgroundColor(0xFF23272F);
        header.setPadding(dp(6), dp(2), dp(2), dp(2));
        FrameLayout buffersWrap = new FrameLayout(this);
        Button buffersBtn = new Button(this);
        buffersBtn.setText("\u2630");
        buffersBtn.setTextColor(0xFFFFFFFF);
        buffersBtn.setBackgroundColor(Color.TRANSPARENT);
        buffersBtn.setOnClickListener(v -> toggleBuffers());
        buffersWrap.addView(buffersBtn);
        mentionDot = tv("\u25CF", 10, 0xFFFF3B30, true);
        mentionDot.setLayoutParams(new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT,
            Gravity.TOP | Gravity.END));
        mentionDot.setVisibility(View.GONE);
        buffersWrap.addView(mentionDot);
        header.addView(buffersWrap);
        LinearLayout titleBox = new LinearLayout(this);
        titleBox.setOrientation(LinearLayout.VERTICAL);
        titleBox.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        titleTv = tv(current, 16, 0xFFFFFFFF, true);
        topicTv = tv("", 11, 0xFF9AA3B2, false);
        topicTv.setSingleLine(true);
        topicTv.setEllipsize(TextUtils.TruncateAt.END);
        titleBox.addView(titleTv); titleBox.addView(topicTv);
        titleBox.setOnClickListener(v -> showTopic());
        header.addView(titleBox);
        usersBtn = new Button(this);
        usersBtn.setText("\uD83D\uDC65");
        usersBtn.setBackgroundColor(Color.TRANSPARENT);
        usersBtn.setOnClickListener(v -> toggleUsers());
        header.addView(usersBtn);
        menuBtn = new Button(this);
        menuBtn.setText("\u22EE");
        menuBtn.setTextColor(0xFFFFFFFF);
        menuBtn.setTextSize(20);
        menuBtn.setBackgroundColor(Color.TRANSPARENT);
        menuBtn.setOnClickListener(v -> channelMenu());
        header.addView(menuBtn);
        buffersBtn.setMinHeight(0);
        buffersBtn.setMinimumHeight(0);
        buffersBtn.setMinWidth(dp(40));
        buffersBtn.setMinimumWidth(dp(40));
        buffersBtn.setPadding(0, dp(4), 0, dp(4));
        usersBtn.setMinHeight(0);
        usersBtn.setMinimumHeight(0);
        usersBtn.setMinWidth(dp(40));
        usersBtn.setMinimumWidth(dp(40));
        usersBtn.setPadding(0, dp(4), 0, dp(4));
        menuBtn.setMinHeight(0);
        menuBtn.setMinimumHeight(0);
        menuBtn.setMinWidth(dp(36));
        menuBtn.setMinimumWidth(dp(36));
        menuBtn.setPadding(0, dp(4), 0, dp(4));
        updateHeaderButtons();
        chatCol.addView(header);
        statusTv = tv(IrcService.connected ? "" : "Connecting...",
            12, 0xFFFFB74D, false);
        statusTv.setPadding(dp(14), dp(4), dp(14), dp(4));
        chatCol.addView(statusTv);
        selectBar = new LinearLayout(this);
        selectBar.setOrientation(LinearLayout.HORIZONTAL);
        selectBar.setGravity(Gravity.CENTER_VERTICAL);
        selectBar.setBackgroundColor(0xFF2E5A88);
        selectBar.setPadding(dp(14), dp(6), dp(6), dp(6));
        selectBar.setVisibility(View.GONE);
        selectTv = tv("1 selected", 15, 0xFFFFFFFF, false);
        selectTv.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        selectBar.addView(selectTv);
        Button copyBtn = new Button(this);
        copyBtn.setText("Copy");
        copyBtn.setTextColor(0xFFFFFFFF);
        copyBtn.setBackgroundColor(Color.TRANSPARENT);
        copyBtn.setOnClickListener(v -> copySelected());
        selectBar.addView(copyBtn);
        Button cancelBtn = new Button(this);
        cancelBtn.setText("Cancel");
        cancelBtn.setTextColor(0xFFFFFFFF);
        cancelBtn.setBackgroundColor(Color.TRANSPARENT);
        cancelBtn.setOnClickListener(v -> clearSelection());
        selectBar.addView(cancelBtn);
        chatCol.addView(selectBar);
        scroll = new ScrollView(this);
        scroll.setLayoutParams(new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        chatTv = new TextView(this);
        chatTv.setTextSize(14);
        chatTv.setTextColor(0xFFE8ECF1);
        chatTv.setTypeface(Typeface.MONOSPACE);
        chatTv.setPadding(dp(4), dp(6), dp(4), dp(6));
        chatTv.setLayoutParams(new ScrollView.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        chatTv.setTextIsSelectable(false);
        chatTv.setOnTouchListener((v, e) -> {
            touchX = e.getX(); touchY = e.getY();
            if (e.getAction() == MotionEvent.ACTION_DOWN) {
                downX = e.getX(); downY = e.getY();
            }
            if (e.getAction() == MotionEvent.ACTION_UP
                    && !selectedLines.isEmpty()
                    && Math.abs(e.getX() - downX) < dp(10)
                    && Math.abs(e.getY() - downY) < dp(10)) {
                int idx = lineAt(e.getX(), e.getY());
                if (idx >= 0) { toggleSelect(idx); return true; }
            }
            return false;
        });
        chatTv.setOnLongClickListener(v -> {
            int idx = lineAt(touchX, touchY);
            if (idx < 0) return false;
            toggleSelect(idx);
            return true;
        });
        scroll.addView(chatTv);
        scroll.setOnScrollChangeListener((v, x, y, oldX, oldY) -> {
            View child = scroll.getChildAt(0);
            if (child != null)
                stickBottom = child.getBottom()
                    - (scroll.getHeight() + y) < dp(80);
        });
        chatCol.addView(scroll);
        suggestBar = new LinearLayout(this);
        suggestBar.setOrientation(LinearLayout.HORIZONTAL);
        suggestBar.setBackgroundColor(0xFF1A1D24);
        suggestBar.setPadding(dp(8), dp(4), dp(8), dp(4));
        suggestBar.setVisibility(View.GONE);
        chatCol.addView(suggestBar);
        LinearLayout inputRow = new LinearLayout(this);
        inputRow.setOrientation(LinearLayout.HORIZONTAL);
        inputRow.setGravity(Gravity.CENTER_VERTICAL);
        inputRow.setBackgroundColor(0xFF23272F);
        inputRow.setPadding(dp(10), dp(0), dp(2), dp(0));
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
        input.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s,
                    int a, int b, int c) {}
            public void onTextChanged(CharSequence s,
                    int a, int b, int c) {}
            public void afterTextChanged(Editable s) {
                updateSuggestions();
            }
        });
        inputRow.addView(input);
        input.setPadding(dp(4), dp(8), dp(4), dp(8));
        input.setMinHeight(0);
        input.setMinimumHeight(0);
        Button sendBtn = new Button(this);
        sendBtn.setText("\u27A4");
        sendBtn.setTextColor(0xFF4FC3F7);
        sendBtn.setBackgroundColor(Color.TRANSPARENT);
        sendBtn.setOnClickListener(v -> send());
        inputRow.addView(sendBtn);
        sendBtn.setMinHeight(0);
        sendBtn.setMinimumHeight(0);
        sendBtn.setMinWidth(dp(44));
        sendBtn.setMinimumWidth(dp(44));
        sendBtn.setPadding(0, dp(8), 0, dp(8));
        chatCol.addView(inputRow);
        chatFrame.addView(chatCol);
        bufferPanel = sidePanel(true);
        ScrollView bs = new ScrollView(this);
        bufferBox = new LinearLayout(this);
        bufferBox.setOrientation(LinearLayout.VERTICAL);
        bufferBox.setPadding(dp(14), dp(14), dp(14), dp(14));
        bs.addView(bufferBox);
        bufferPanel.addView(bs);
        chatFrame.addView(bufferPanel);
        userPanel = sidePanel(false);
        ScrollView us = new ScrollView(this);
        userBox = new LinearLayout(this);
        userBox.setOrientation(LinearLayout.VERTICAL);
        userBox.setPadding(dp(10), dp(8), dp(10), dp(8));
        us.addView(userBox);
        userPanel.addView(us);
        chatFrame.addView(userPanel);
        root.addView(chatFrame);
        root.addView(divider());
        root.addView(footer());
        root.addView(bottomNav());
        setContentView(root);
        mentionBuffers.remove(current);
        updateMentionDot();
        updateTopic();
        stickBottom = true;
        rebuild();
        rebuildUsers();
        rebuildBuffers();
        if (IrcService.instance != null
                && current.startsWith("#"))
            IrcService.instance.sendRaw("MODE " + current);
    }

    private void updateSuggestions() {
        if (suggestBar == null || input == null) return;
        suggestBar.removeAllViews();
        String text = input.getText().toString();
        int cursor = input.getSelectionStart();
        if (cursor < 0) cursor = text.length();
        if (cursor > text.length()) cursor = text.length();
        String before = text.substring(0, cursor);
        int at = before.lastIndexOf('@');
        Map<String, String> m = IrcService.users.get(current);
        if (at < 0 || m == null
                || before.substring(at).contains(" ")) {
            suggestBar.setVisibility(View.GONE);
            return;
        }
        String partial = before.substring(at + 1).toLowerCase();
        List<String> matches = new ArrayList<>();
        for (String name : m.keySet())
            if (name.toLowerCase().startsWith(partial)
                    && !name.equalsIgnoreCase(myNick)
                    && !name.equalsIgnoreCase(IrcService.myNick))
                matches.add(name);
        Collections.sort(matches, String.CASE_INSENSITIVE_ORDER);
        if (matches.isEmpty()) {
            suggestBar.setVisibility(View.GONE);
            return;
        }
        for (String name : matches.subList(0,
                Math.min(6, matches.size()))) {
            TextView chip = tv(name, 14, nickColor(name), false);
            chip.setPadding(dp(10), dp(6), dp(10), dp(6));
            chip.setBackground(rounded(0xFF23272F, 14, 0));
            LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.rightMargin = dp(6);
            chip.setLayoutParams(lp);
            chip.setOnClickListener(v -> {
                String t = input.getText().toString();
                int cur = input.getSelectionStart();
                if (cur < 0) cur = t.length();
                int a = t.substring(0, cur).lastIndexOf('@');
                if (a < 0) return;
                String insert = name + (a == 0 ? ": " : " ");
                String nt = t.substring(0, a) + insert
                    + t.substring(cur);
                input.setText(nt);
                input.setSelection(a + insert.length());
            });
            suggestBar.addView(chip);
        }
        suggestBar.setVisibility(View.VISIBLE);
    }

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty() || IrcService.instance == null) return;
        input.setText("");
        if (suggestBar != null)
            suggestBar.setVisibility(View.GONE);
        if (text.startsWith("/join ")) {
            String ch = text.substring(6).trim();
            IrcService.instance.sendRaw("JOIN " + ch);
            switchTo(ch);
        } else if (text.startsWith("/part")) {
            closeBuffer(current);
        } else if (text.startsWith("/me ")) {
            IrcService.instance.sendAction(
                current, text.substring(4));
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
        } else if (text.startsWith("/ns ")) {
            IrcService.instance.sendRaw(
                "PRIVMSG NickServ :" + text.substring(4));
        } else if (text.startsWith("/cs ")) {
            IrcService.instance.sendRaw(
                "PRIVMSG ChanServ :" + text.substring(4));
        } else if (text.startsWith("/ms ")) {
            IrcService.instance.sendRaw(
                "PRIVMSG MemoServ :" + text.substring(4));
        } else if (text.startsWith("/os ")) {
            IrcService.instance.sendRaw(
                "PRIVMSG OperServ :" + text.substring(4));
        } else if (text.startsWith("/mode ")) {
            String rest = text.substring(6).trim();
            if (rest.startsWith("+") || rest.startsWith("-"))
                rest = current + " " + rest;
            IrcService.instance.sendRaw("MODE " + rest);
        } else if (text.startsWith("/topic ")) {
            IrcService.instance.sendRaw(
                "TOPIC " + current + " :" + text.substring(7));
        } else if (text.startsWith("/kick ")) {
            String[] p = text.substring(6).split(" ", 2);
            IrcService.instance.sendRaw("KICK " + current
                + " " + p[0]
                + (p.length > 1 ? " :" + p[1] : ""));
        } else if (text.startsWith("/query ")) {
            switchTo(text.substring(7).trim());
        } else if (text.startsWith("/notice ")) {
            String[] p = text.substring(8).split(" ", 2);
            if (p.length == 2)
                IrcService.instance.sendRaw(
                    "NOTICE " + p[0] + " :" + p[1]);
        } else if (text.startsWith("/raw ")) {
            IrcService.instance.sendRaw(text.substring(5));
        } else if (text.startsWith("/")) {
            IrcService.instance.sendRaw(text.substring(1));
        } else if (current.startsWith("*")) {
            Toast.makeText(this,
                "Type a command, e.g. /ns help",
                Toast.LENGTH_SHORT).show();
        } else {
            IrcService.instance.sendMsg(current, text);
        }
        stickBottom = true;
    }

    private String strip(String s) {
        if (s == null) return "";
        return s.replaceAll("\u0003[0-9]{0,2}(,[0-9]{1,2})?", "")
            .replace("\u0002", "").replace("\u001F", "")
            .replace("\u001D", "").replace("\u000F", "");
    }

    private boolean mentionsMe(String body) {
        if (myNick == null || myNick.isEmpty() || body == null)
            return false;
        Pattern p = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_\\[\\]\\\\`^{|}-])"
            + Pattern.quote(myNick)
            + "(?![A-Za-z0-9_\\[\\]\\\\`^{|}-])");
        return p.matcher(body).find();
    }

    private void appendColored(SpannableStringBuilder sb,
            String s, int color) {
        int start = sb.length();
        sb.append(s);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
    }

    private void appendHighlighted(SpannableStringBuilder sb,
            String s, int color) {
        int start = sb.length();
        sb.append(s);
        sb.setSpan(new ForegroundColorSpan(color), start, sb.length(),
            Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        sb.setSpan(new BackgroundColorSpan(0xFF5A3D00),
            start, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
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
        String prevNick = null;
        lineRanges.clear();
        lineCopies.clear();
        int lineIndex = 0;
        for (IrcService.Line l : list) {
            int lineStart = sb.length();
            String time = "[" + fmt.format(new Date(l.time)) + "] ";
            String body = strip(l.text);
            boolean mention = l.nick != null
                && !l.nick.equalsIgnoreCase(myNick)
                && mentionsMe(body);
            boolean kickMode = l.type.equals("kick")
                || l.type.equals("mode")
                || ((l.nick == null || l.nick.isEmpty())
                    && (body.contains(" kicked ")
                        || body.contains(" sets mode ")));
            if (l.type.equals("motd")) {
                if (body.toLowerCase()
                        .contains("message of the day")) {
                    appendColored(sb, time, 0xFF7A8494);
                    appendColored(sb, body + "\n", 0xFFE8ECF1);
                } else {
                    appendColored(sb, body + "\n", 0xFFE8ECF1);
                }
            } else if (kickMode) {
                appendColored(sb, time, 0xFF7A8494);
                String s = (l.nick == null || l.nick.isEmpty()
                    ? body : l.nick + " " + body) + "\n";
                boolean ban = false;
                String[] bw = body.split(" ");
                if (bw.length > 2 && bw[0].equals("sets")
                        && bw[1].equals("mode"))
                    ban = bw[2].contains("b");
                int modeColor = (l.type.equals("kick") || ban)
                    ? 0xFFFF5252 : 0xFFF2A81D;
                appendColored(sb, s, modeColor);
            } else if (l.type.equals("join") || l.type.equals("part")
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
                String s = "* " + l.nick + " " + body + "\n";
                if (mention) appendHighlighted(sb, s, 0xFFFFFFFF);
                else appendColored(sb, s, nickColor(l.nick));
            } else if (l.type.equals("notice")) {
                appendColored(sb, time, 0xFF7A8494);
                String s = "-" + l.nick + "- " + body + "\n";
                if (mention) appendHighlighted(sb, s, 0xFFFFFFFF);
                else appendColored(sb, s, 0xFFFFB74D);
            } else {
                appendColored(sb, time, 0xFF7A8494);
                boolean sameServer = l.nick.equals(prevNick)
                    && (current.startsWith("*")
                        || l.nick.contains("."));
                if (mention) {
                    if (!sameServer)
                        appendHighlighted(sb, "<" + l.nick + "> ",
                            nickColor(l.nick));
                    appendHighlighted(sb, body + "\n", 0xFFFFFFFF);
                } else {
                    if (!sameServer)
                        appendColored(sb, "<" + l.nick + "> ",
                            nickColor(l.nick));
                    appendColored(sb, body + "\n", 0xFFE8ECF1);
                }
            }
            prevNick = l.nick;
            lineRanges.add(new int[]{lineStart, sb.length()});
            if (l.type.equals("motd"))
                lineCopies.add(body.toLowerCase()
                    .contains("message of the day")
                    ? time + body : body);
            else if (l.nick == null || l.nick.isEmpty())
                lineCopies.add(time + body);
            else if (l.type.equals("action"))
                lineCopies.add(time + "* " + l.nick + " " + body);
            else if (l.type.equals("join") || l.type.equals("part")
                    || l.type.equals("quit") || l.type.equals("nick")
                    || l.type.equals("kick") || l.type.equals("mode"))
                lineCopies.add(time + l.nick + " " + body);
            else
                lineCopies.add(time + "<" + l.nick + "> " + body);
            if (selectedLines.contains(lineIndex))
                sb.setSpan(new BackgroundColorSpan(0xFF2E5A88),
                    lineStart, sb.length(),
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            lineIndex++;
        }
        chatTv.setText(sb);
        if (stickBottom)
            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
    }

    private int lineAt(float x, float y) {
        if (chatTv.getLayout() == null) return -1;
        int offset = chatTv.getOffsetForPosition(x, y);
        for (int i = 0; i < lineRanges.size(); i++)
            if (offset >= lineRanges.get(i)[0]
                    && offset < lineRanges.get(i)[1]) return i;
        return -1;
    }

    private void toggleSelect(int idx) {
        if (selectedLines.contains(idx)) selectedLines.remove(idx);
        else selectedLines.add(idx);
        updateSelectBar();
        rebuild();
    }

    private void updateSelectBar() {
        if (selectBar == null) return;
        selectBar.setVisibility(selectedLines.isEmpty()
            ? View.GONE : View.VISIBLE);
        selectTv.setText(selectedLines.size() + " selected");
    }

    private void clearSelection() {
        selectedLines.clear();
        updateSelectBar();
        rebuild();
    }

    private void copySelected() {
        List<Integer> idx = new ArrayList<>(selectedLines);
        Collections.sort(idx);
        List<String> out = new ArrayList<>();
        for (int i : idx)
            if (i < lineCopies.size()) out.add(lineCopies.get(i));
        android.content.ClipboardManager cm =
            (android.content.ClipboardManager)
            getSystemService(CLIPBOARD_SERVICE);
        cm.setPrimaryClip(ClipData.newPlainText("chat",
            TextUtils.join("\n", out)));
        Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show();
        clearSelection();
    }

    private void updateHeaderButtons() {
        int vis = current.startsWith("#")
            ? View.VISIBLE : View.GONE;
        if (usersBtn != null) usersBtn.setVisibility(vis);
        if (menuBtn != null) menuBtn.setVisibility(vis);
    }

    private void refreshHeader() {
        titleTv.setText(current);
        input.setHint("Message " + current);
        updateTopic();
        updateHeaderButtons();
    }

    private void updateTopic() {
        if (topicTv == null) return;
        String topic = IrcService.topics
            .getOrDefault(current, "");
        String modes = IrcService.chanModes
            .getOrDefault(current, "");
        if (!modes.isEmpty())
            topic = topic.isEmpty()
                ? "Modes: " + modes
                : "Modes: " + modes + " \u2022 " + topic;
        topicTv.setText(topic);
    }

    private String topicText() {
        String topic = strip(IrcService.topics
            .getOrDefault(current, "")).trim();
        String modes = IrcService.chanModes
            .getOrDefault(current, "");
        String setBy = IrcService.topicSetBy
            .getOrDefault(current, "");
        String msg = topic.isEmpty() ? "No topic" : topic;
        if (!setBy.isEmpty())
            msg += "\n\n- Set by " + setBy;
        if (!modes.isEmpty())
            msg += "\n\nMode: " + modes;
        return msg;
    }

    private void showTopic() {
        if (!current.startsWith("#")) return;
        if (IrcService.instance != null)
            IrcService.instance.sendRaw("TOPIC " + current);
        topicDlg = new AlertDialog.Builder(this)
            .setTitle("Topic for " + current)
            .setMessage(topicText())
            .setPositiveButton("OK", null)
            .setNeutralButton("Edit", (d, w) -> editTopic())
            .show();
    }

    private void editTopic() {
        String topic = strip(IrcService.topics
            .getOrDefault(current, "")).trim();
        EditText et = new EditText(this);
        et.setText(topic);
        et.setSelection(et.getText().length());
        et.setHint("Topic for " + current);
        et.setTextColor(0xFFFFFFFF);
        et.setHintTextColor(0xFF5A6270);
        LinearLayout wrap = new LinearLayout(this);
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(et, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT));
        new AlertDialog.Builder(this)
            .setTitle("Edit topic")
            .setView(wrap)
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("SAVE", (d, w) -> {
                if (IrcService.instance != null)
                    IrcService.instance.sendRaw("TOPIC " + current
                        + " :" + et.getText().toString());
            }).show();
    }

    private void switchTo(String name) {
        current = name;
        mentionBuffers.remove(name);
        updateMentionDot();
        bufferPanel.setVisibility(View.GONE);
        userPanel.setVisibility(View.GONE);
        selectedLines.clear();
        updateSelectBar();
        stickBottom = true;
        refreshHeader(); rebuild(); rebuildUsers(); rebuildBuffers();
        if (IrcService.instance != null
                && current.startsWith("#"))
            IrcService.instance.sendRaw("MODE " + current);
    }

    private void closeBuffer(String name) {
        if (name.startsWith("#") && IrcService.instance != null)
            IrcService.instance.sendRaw("PART " + name);
        synchronized (IrcService.buffers) {
            IrcService.buffers.remove(name);
        }
        IrcService.users.remove(name);
        IrcService.topics.remove(name);
        mentionBuffers.remove(name);
        updateMentionDot();
        if (name.equals(current)) {
            String next = null;
            synchronized (IrcService.buffers) {
                if (IrcService.buffers.containsKey("#kampung"))
                    next = "#kampung";
                else if (!IrcService.buffers.isEmpty())
                    next = IrcService.buffers.keySet().iterator().next();
            }
            current = next != null ? next : "#kampung";
            mentionBuffers.remove(current);
            updateMentionDot();
            selectedLines.clear();
            updateSelectBar();
            stickBottom = true;
            refreshHeader(); rebuild(); rebuildUsers();
        }
        rebuildBuffers();
    }

    private void channelMenu() {
        String[] items = {"Edit topic", "Ban list",
            "Ignore list", "Clear chat", "Leave \u00D7"};
        new AlertDialog.Builder(this).setTitle(current)
            .setItems(items, (d, which) -> {
                switch (items[which]) {
                    case "Edit topic":
                        editTopic();
                        break;
                    case "Ban list":
                        if (IrcService.instance == null) return;
                        IrcService.banLists.put(current,
                            new ArrayList<>());
                        IrcService.instance.sendRaw(
                            "MODE " + current + " +b");
                        Toast.makeText(this,
                            "Loading ban list...",
                            Toast.LENGTH_SHORT).show();
                        break;
                    case "Ignore list":
                        showIgnoreList();
                        break;
                    case "Clear chat":
                        clearChat();
                        break;
                    case "Leave \u00D7":
                        closeBuffer(current);
                        break;
                }
            }).show();
    }

    private void showIgnoreList() {
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        List<String> list =
            new ArrayList<>(IrcService.ignored);
        Collections.sort(list, String.CASE_INSENSITIVE_ORDER);
        if (list.isEmpty())
            box.addView(tv("No ignored users",
                15, 0xFF9AA3B2, false));
        for (String nick : list) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            TextView t = tv(nick, 16, 0xFFFFFFFF, false);
            t.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            row.addView(t);
            TextView x = tv("\u00D7", 26, 0xFFE57373, false);
            x.setGravity(Gravity.CENTER);
            x.setPadding(dp(14), dp(6), dp(6), dp(6));
            x.setOnClickListener(v -> {
                IrcService.ignored.remove(nick);
                row.setVisibility(View.GONE);
                Toast.makeText(this, nick + " unignored",
                    Toast.LENGTH_SHORT).show();
            });
            row.addView(x);
            box.addView(row);
        }
        sv.addView(box);
        new AlertDialog.Builder(this)
            .setTitle("Ignore list")
            .setView(sv)
            .setPositiveButton("CLOSE", null)
            .show();
    }

    private void clearChat() {
        new AlertDialog.Builder(this)
            .setTitle("Clear history for " + current + "?")
            .setMessage("This cannot be undone.")
            .setNegativeButton("CANCEL", null)
            .setPositiveButton("CLEAR HISTORY", (d, w) -> {
                synchronized (IrcService.buffers) {
                    List<IrcService.Line> list =
                        IrcService.buffers.get(current);
                    if (list != null) list.clear();
                }
                selectedLines.clear();
                updateSelectBar();
                rebuild();
            }).show();
    }

    private String timeAgo(long ts) {
        long diff = System.currentTimeMillis() / 1000 - ts;
        if (diff < 60) return "just now";
        if (diff < 3600) {
            long m = diff / 60;
            return m + (m == 1 ? " minute ago" : " minutes ago");
        }
        if (diff < 86400) {
            long h = diff / 3600;
            return h + (h == 1 ? " hour ago" : " hours ago");
        }
        long d = diff / 86400;
        return d + (d == 1 ? " day ago" : " days ago");
    }

    private void showBanList(String ch) {
        List<String[]> list = IrcService.banLists
            .getOrDefault(ch, new ArrayList<>());
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(8), dp(16), dp(8));
        if (list.isEmpty())
            box.addView(tv("No bans", 15, 0xFF9AA3B2, false));
        for (String[] e : list) {
            String mask = e[0];
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(10), 0, dp(10));
            LinearLayout texts = new LinearLayout(this);
            texts.setOrientation(LinearLayout.VERTICAL);
            texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            texts.addView(tv(mask, 16, 0xFFFFFFFF, false));
            long ts = 0;
            try { ts = Long.parseLong(e[2]); }
            catch (Exception ignored) {}
            TextView sub = tv("Set " + timeAgo(ts)
                + " by " + e[1], 13, 0xFF9AA3B2, false);
            sub.setTypeface(Typeface.DEFAULT, Typeface.ITALIC);
            texts.addView(sub);
            row.addView(texts);
            TextView x = tv("\u00D7", 26, 0xFFE57373, false);
            x.setGravity(Gravity.CENTER);
            x.setPadding(dp(14), dp(6), dp(6), dp(6));
            x.setOnClickListener(v -> {
                if (IrcService.instance != null)
                    IrcService.instance.sendRaw(
                        "MODE " + ch + " -b " + mask);
                row.setVisibility(View.GONE);
                Toast.makeText(this, "Unbanned " + mask,
                    Toast.LENGTH_SHORT).show();
            });
            row.addView(x);
            box.addView(row);
        }
        sv.addView(box);
        new AlertDialog.Builder(this)
            .setTitle("Ban list for " + ch)
            .setView(sv)
            .setPositiveButton("CLOSE", null)
            .show();
    }

    private void toggleBuffers() {
        if (bufferPanel.getVisibility() == View.VISIBLE) {
            bufferPanel.setVisibility(View.GONE);
        } else {
            userPanel.setVisibility(View.GONE);
            rebuildBuffers();
            bufferPanel.setVisibility(View.VISIBLE);
        }
    }

    private void toggleUsers() {
        if (userPanel.getVisibility() == View.VISIBLE) {
            userPanel.setVisibility(View.GONE);
        } else {
            bufferPanel.setVisibility(View.GONE);
            if (IrcService.instance != null
                    && current.startsWith("#"))
                IrcService.instance.sendRaw("WHO " + current);
            rebuildUsers();
            userPanel.setVisibility(View.VISIBLE);
        }
    }

    private void updateMentionDot() {
        if (mentionDot != null)
            mentionDot.setVisibility(mentionBuffers.isEmpty()
                ? View.GONE : View.VISIBLE);
    }

    private void bufferHeader(String s) {
        TextView head = tv(s, 12, 0xFFF2A81D, true);
        head.setLetterSpacing(0.12f);
        head.setPadding(dp(10), dp(16), dp(10), dp(6));
        bufferBox.addView(head);
    }

    private void addBufferRow(String name) {
        boolean active = name.equals(current);
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        if (active) row.setBackground(rounded(0xFF111111, 10, 0));
        TextView t = tv(name, 16,
            active ? 0xFFF2A81D : 0xFFE8ECF1, active);
        t.setPadding(dp(10), dp(12), dp(4), dp(12));
        t.setLayoutParams(new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1));
        t.setOnClickListener(v -> switchTo(name));
        row.addView(t);
        if (mentionBuffers.contains(name)) {
            TextView dot = tv("\u25CF", 11, 0xFFFF3B30, true);
            dot.setPadding(dp(2), 0, dp(2), 0);
            row.addView(dot);
        }
        TextView x = tv("\u00D7", 20, 0xFF9AA3B2, false);
        x.setGravity(Gravity.CENTER);
        x.setPadding(dp(10), dp(8), dp(10), dp(8));
        x.setOnClickListener(v -> closeBuffer(name));
        row.addView(x);
        bufferBox.addView(row);
    }

    private boolean isService(String name) {
        String n = name.toLowerCase();
        return name.startsWith("*")
            || n.endsWith("serv")
            || n.equals("global")
            || n.equals("kampungchat");
    }

    private void rebuildBuffers() {
        if (bufferBox == null) return;
        bufferBox.removeAllViews();
        List<String> names = new ArrayList<>();
        names.add("#kampung");
        synchronized (IrcService.buffers) {
            for (String k : IrcService.buffers.keySet())
                if (!names.contains(k)) names.add(k);
        }
        List<String> channels = new ArrayList<>();
        List<String> services = new ArrayList<>();
        List<String> chats = new ArrayList<>();
        for (String name : names) {
            if (name.startsWith("#")) channels.add(name);
            else if (name.equals("*status")) services.add(name);
            else if (isService(name)) { /* service masuk status */ }
            else chats.add(name);
        }
        if (!services.isEmpty()) {
            bufferHeader("SERVICE");
            for (String name : services) addBufferRow(name);
        }
        if (!channels.isEmpty()) {
            bufferHeader("CHANNELS");
            for (String name : channels) addBufferRow(name);
        }
        if (!chats.isEmpty()) {
            bufferHeader("PM");
            for (String name : chats) addBufferRow(name);
        }
        TextView disc = tv("Disconnect", 16, 0xFFE57373, false);
        disc.setPadding(dp(10), dp(18), dp(10), dp(12));
        disc.setOnClickListener(v -> {
            if (IrcService.instance != null)
                IrcService.instance.disconnect();
            IrcService.buffers.clear();
            mentionBuffers.clear();
            showConnect();
        });
        bufferBox.addView(disc);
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
            head.setPadding(0, dp(8), 0, dp(2));
            userBox.addView(head);
            for (String name : names) {
                TextView nt = tv(prefixes[i] + name,
                    14, nickColor(name), false);
                nt.setPadding(0, dp(3), 0, dp(3));
                nt.setOnClickListener(v -> userMenu(name));
                userBox.addView(nt);
            }
        }
    }

    private boolean hasAccess() {
        Map<String, String> m = IrcService.users.get(current);
        if (m == null) return false;
        for (Map.Entry<String, String> e : m.entrySet())
            if (e.getKey().equalsIgnoreCase(IrcService.myNick))
                return !e.getValue().isEmpty()
                    && "~&@%".contains(e.getValue());
        return false;
    }

    private String banMask(String nick) {
        String hm = IrcService.masks.get(nick.toLowerCase());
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
            items.add("Op (+o)");
            items.add("Deop (-o)");
            items.add("Voice (+)");
            items.add("Devoice (-)");
            items.add("Kick");
            items.add("Ban");
            items.add("Kick + Ban");
        }
        ScrollView sv = new ScrollView(this);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(4), dp(4), dp(4), dp(4));
        sv.addView(box);
        AlertDialog dlg = new AlertDialog.Builder(this)
            .setTitle(nick).setView(sv).create();
        for (String item : items) {
            TextView row = tv(item, 15, 0xFFE8ECF1, false);
            row.setPadding(dp(20), dp(9), dp(20), dp(9));
            row.setOnClickListener(v -> {
                dlg.dismiss();
                if (IrcService.instance == null) return;
                switch (item) {
                    case "PM": switchTo(nick); break;
                    case "Whois":
                        whoisAsInfo = false;
                        IrcService.instance.sendRaw("WHOIS " + nick);
                        break;
                    case "Copy hostmask": {
                        String hm = IrcService.masks
                            .get(nick.toLowerCase());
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
                    case "Op (+o)":
                        IrcService.instance.sendRaw(
                            "MODE " + current + " +o " + nick);
                        break;
                    case "Deop (-o)":
                        IrcService.instance.sendRaw(
                            "MODE " + current + " -o " + nick);
                        break;
                    case "Voice (+)":
                        IrcService.instance.sendRaw(
                            "MODE " + current + " +v " + nick);
                        break;
                    case "Devoice (-)":
                        IrcService.instance.sendRaw(
                            "MODE " + current + " -v " + nick);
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
                            "KICK " + current + " " + nick
                            + " :Banned");
                        break;
                }
            });
            box.addView(row);
        }
        dlg.show();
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

    private void postNotification(IrcService.Line l, String body) {
        NotificationManager nm = (NotificationManager)
            getSystemService(NOTIFICATION_SERVICE);
        if (nm == null) return;
        String channelId = "chat3_mentions";
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(
                channelId, "Chat mentions",
                NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        Intent intent = new Intent(this, Chat3Activity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP
            | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this,
            l.target.hashCode(), intent,
            PendingIntent.FLAG_UPDATE_CURRENT
                | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, channelId)
            : new Notification.Builder(this);
        String title = l.target.startsWith("#")
            ? l.nick + " in " + l.target : l.nick;
        Notification n = builder
            .setSmallIcon(android.R.drawable.sym_action_chat)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build();
        nm.notify(l.target.hashCode(), n);
    }

    private void checkMention(IrcService.Line l) {
        if (l.target == null || l.target.startsWith("*")) return;
        if (l.type.equals("mode") || l.type.equals("kick"))
            return;
        if (l.nick == null || l.nick.equalsIgnoreCase(myNick)) return;
        if (l.type.equals("join") || l.type.equals("part")
                || l.type.equals("quit") || l.type.equals("nick"))
            return;
        String body = strip(l.text);
        boolean pm = !l.target.startsWith("#")
            && !l.target.startsWith("*");
        if (!pm && !mentionsMe(body)) return;
        if (l.target.equals(current)) return;
        mentionBuffers.add(l.target);
        updateMentionDot();
        if (bufferPanel != null
                && bufferPanel.getVisibility() == View.VISIBLE)
            rebuildBuffers();
        postNotification(l, body);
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
            checkMention(l);
            if (chatTv == null) return;
            if (l.target.equals(current)) rebuild();
            if (bufferPanel != null
                    && bufferPanel.getVisibility() == View.VISIBLE)
                rebuildBuffers();
        });
    }
    @Override public void onUsers(String ch) {
        runOnUiThread(() -> { if (ch.equals(current)) rebuildUsers(); });
    }
    @Override public void onTopic(String ch, String topic) {
        runOnUiThread(() -> {
            if (ch.equals(current)) {
                updateTopic();
                if (topicDlg != null && topicDlg.isShowing())
                    topicDlg.setMessage(topicText());
            }
        });
    }
    @Override public void onBanList(String ch) {
        runOnUiThread(() -> showBanList(ch));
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
