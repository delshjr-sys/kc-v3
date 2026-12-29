package com.kampungchat.app;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.*;
import java.net.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;
import javax.net.ssl.*;

public class IrcService extends Service {
    public static class Line {
        public String target, nick, text, type;
        public long time;
        Line(String t, String n, String x, String ty) {
            target = t; nick = n; text = x; type = ty; time = System.currentTimeMillis();
        }
    }
    public interface Listener {
        void onLine(Line l);
        void onUsers(String channel);
        void onTopic(String channel, String topic);
        void onBanList(String channel);
        void onStatus(String s);
        void onWhois(String nick, String info);
    }

    public static final String STATUS = "*status";
    public static IrcService instance;
    public static final Map<String, List<Line>> buffers = new LinkedHashMap<>();
    public static final Map<String, Map<String, String>> users = new HashMap<>();
    public static final Map<String, String> topics = new HashMap<>();
    public static final Map<String, String> topicSetBy = new HashMap<>();
    public static final Map<String, String> chanModes = new HashMap<>();
    public static final Map<String, String> masks = new HashMap<>();
    public static final Map<String, List<String[]>> banLists = new HashMap<>();
    public static final Set<String> ignored = new HashSet<>();
    public static String myNick = "";
    public static boolean connected = false;

    private Listener listener;
    private Socket socket;
    private BufferedWriter out;
    private String nick, pass, channel = "#kampung";
    private boolean wantConnected = false;
    private final StringBuilder whoisBuf = new StringBuilder();
    private String whoisNick = "";
    private boolean whoisAway = false;
    private final ExecutorService sender = Executors.newSingleThreadExecutor();
    private int notifId = 100;

    public void setListener(Listener l) { listener = l; }

    public static String stripCodes(String s) {
        if (s == null) return "";
        return s.replaceAll("\u0003[0-9]{0,2}(,[0-9]{1,2})?", "")
                .replace("\u0002", "").replace("\u001F", "")
                .replace("\u000F", "").replace("\u001D", "").replace("\u001E", "");
    }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(new NotificationChannel(
                "irc", "Chat", NotificationManager.IMPORTANCE_LOW));
            NotificationChannel alert = new NotificationChannel(
                "chat3_alerts_v2", "Chat messages", NotificationManager.IMPORTANCE_HIGH);
            alert.enableVibration(true);
            nm.createNotificationChannel(alert);
        }
        Intent openApp = new Intent(this, Chat3Activity.class);
        openApp.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent openPi = PendingIntent.getActivity(this, 1, openApp,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "irc") : new Notification.Builder(this);
        Notification n = b.setContentTitle("KampungChat")
            .setContentText("Chatroom 3 connected")
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentIntent(openPi)
            .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(2, n);
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && i.hasExtra("nick")) {
            nick = i.getStringExtra("nick");
            pass = i.getStringExtra("pass");
            String ch = i.getStringExtra("channel");
            if (ch != null && !ch.isEmpty()) channel = ch;
            myNick = nick;
            wantConnected = true;
            if (!connected) new Thread(this::connectLoop).start();
        }
        return START_STICKY;
    }

    private void connectLoop() {
        int delay = 3;
        String lastError = "";
        while (wantConnected) {
            try {
                status("Connecting...");
                SSLSocket ssl = null;
                Exception lastFail = null;
                int[] ports = {6697, 7000};
                outer:
                for (InetAddress a : InetAddress.getAllByName("irc.kampungchat.org")) {
                    if (!(a instanceof Inet4Address)) continue;
                    for (int port : ports) {
                        try {
                            status("Connecting " + a.getHostAddress() + ":" + port + "...");
                            SSLSocket s = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
                            s.connect(new InetSocketAddress(a, port), 8000);
                            s.startHandshake();
                            ssl = s;
                            break outer;
                        } catch (Exception e) { lastFail = e; }
                    }
                }
                if (ssl == null) throw lastFail != null ? lastFail
                    : new UnknownHostException("No IPv4 address");
                socket = ssl;
                socket.setSoTimeout(0);
                delay = 3;
                BufferedReader in = new BufferedReader(
                    new InputStreamReader(socket.getInputStream(), "UTF-8"));
                out = new BufferedWriter(
                    new OutputStreamWriter(socket.getOutputStream(), "UTF-8"));
                sendRaw("NICK " + nick);
                sendRaw("USER " + nick + " 0 * :KampungChat Android User");
                String line;
                while ((line = in.readLine()) != null) {
                    try { handle(line); } catch (Exception e) {
                        addLine(new Line(STATUS, "KampungChat",
                            "Error: " + e.getMessage(), "notice"));
                    }
                }
            } catch (Exception e) {
                lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                status("Disconnected: " + lastError);
            }
            connected = false;
            out = null;
            if (wantConnected) {
                status("Reconnecting in " + delay + "s... (" + lastError + ")");
                try { Thread.sleep(delay * 1000L); } catch (Exception ignored2) {}
                delay = Math.min(delay * 2, 60);
            }
        }
    }

    public void sendRaw(String s) {
        sender.execute(() -> {
            try {
                if (out != null) { out.write(s + "\r\n"); out.flush(); }
            } catch (Exception ignored2) {}
        });
    }

    public void sendMsg(String target, String text) {
        sendRaw("PRIVMSG " + target + " :" + text);
        addLine(new Line(target, myNick, text, "msg"));
    }

    public void sendAction(String target, String text) {
        sendRaw("PRIVMSG " + target
            + " :\u0001ACTION " + text + "\u0001");
        addLine(new Line(target, myNick, text, "action"));
    }

    public void disconnect() {
        wantConnected = false;
        sendRaw("QUIT :KampungChat Android");
        new Thread(() -> {
            try { Thread.sleep(400); } catch (Exception ignored2) {}
            try { if (socket != null) socket.close(); } catch (Exception ignored2) {}
        }).start();
        connected = false;
        stopSelf();
    }

    private void status(String s) {
        addLine(new Line(STATUS, "KampungChat", s, "notice"));
        if (listener != null) listener.onStatus(s);
    }

    private void addLine(Line l) {
        synchronized (buffers) {
            List<Line> list = buffers.get(l.target);
            if (list == null) { list = new ArrayList<>(); buffers.put(l.target, list); }
            list.add(l);
            if (list.size() > 500) list.remove(0);
        }
        if (listener != null) listener.onLine(l);
    }

    private void notifyMsg(String title, String text) {
        Intent open = new Intent(this, Chat3Activity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "chat3_alerts_v2")
            : new Notification.Builder(this);
        Notification n = b.setContentTitle(title)
            .setContentText(text)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_MESSAGE)
            .setPriority(Notification.PRIORITY_HIGH)
            .setDefaults(Notification.DEFAULT_ALL)
            .build();
        getSystemService(NotificationManager.class).notify(notifId++, n);
    }

    private String idleText(long sec) {
        long d = sec / 86400, h = sec % 86400 / 3600, m = sec % 3600 / 60, s = sec % 60;
        if (d > 0) return d + "d " + h + "h " + m + "m " + s + "s";
        if (h > 0) return h + "h " + m + "m " + s + "s";
        if (m > 0) return m + "m " + s + "s";
        return s + "s";
    }

    private long num(String s) {
        try { return Long.parseLong(s.replace(":", "").trim()); }
        catch (Exception e) { return 0; }
    }

    private boolean isServiceNick(String n) {
        String s = n.toLowerCase();
        return s.endsWith("serv") || s.equals("global")
            || s.equals("kampungchat") || n.contains(".");
    }

    private boolean mentionsMe(String text) {
        if (myNick == null || myNick.isEmpty()) return false;
        Pattern p = Pattern.compile(
            "(?i)(?<![A-Za-z0-9_\\[\\]\\\\`^{|}-])"
            + Pattern.quote(myNick)
            + "(?![A-Za-z0-9_\\[\\]\\\\`^{|}-])");
        return p.matcher(stripCodes(text)).find();
    }

    private void applyMode(String ch, String modes) {
        Map<String, String> m = users.get(ch);
        if (m == null) return;
        String[] tok = modes.trim().split("\\s+");
        if (tok.length == 0) return;
        String modeStr = tok[0];
        int param = 1;
        boolean adding = true;
        String order = "~&@%+";
        for (int i = 0; i < modeStr.length(); i++) {
            char c = modeStr.charAt(i);
            if (c == '+') { adding = true; continue; }
            if (c == '-') { adding = false; continue; }
            boolean takesParam = "beIkqaohv".indexOf(c) >= 0
                || (c == 'l' && adding);
            String target = null;
            if (takesParam && param < tok.length)
                target = tok[param++];
            String prefix = null;
            switch (c) {
                case 'q': prefix = "~"; break;
                case 'a': prefix = "&"; break;
                case 'o': prefix = "@"; break;
                case 'h': prefix = "%"; break;
                case 'v': prefix = "+"; break;
                default: break;
            }
            if (prefix == null || target == null) continue;
            String key = null;
            for (String k : m.keySet())
                if (k.equalsIgnoreCase(target)) { key = k; break; }
            if (key == null) continue;
            String cur = m.get(key);
            if (adding) {
                if (cur.isEmpty()
                        || order.indexOf(prefix) < order.indexOf(cur))
                    m.put(key, prefix);
            } else {
                if (cur.equals(prefix)) m.put(key, "");
            }
        }
        if (listener != null) listener.onUsers(ch);
    }

    private void handle(String raw) {
        if (raw.startsWith("PING")) { sendRaw("PONG" + raw.substring(4)); return; }
        String prefix = "", rest = raw;
        if (raw.startsWith(":")) {
            int sp = raw.indexOf(' ');
            if (sp < 0) return;
            prefix = raw.substring(1, sp);
            rest = raw.substring(sp + 1);
        }
        String fromNick = prefix.contains("!") ? prefix.substring(0, prefix.indexOf('!')) : prefix;
        String ident = "", host = "";
        if (prefix.contains("!") && prefix.contains("@")) {
            ident = prefix.substring(prefix.indexOf('!') + 1, prefix.indexOf('@'));
            host = prefix.substring(prefix.indexOf('@') + 1);
        }
        String mask = ident.isEmpty() ? "" : " (" + ident + "@" + host + ")";
        if (!ident.isEmpty()) masks.put(fromNick.toLowerCase(), ident + "@" + host);
        String[] parts = rest.split(" ", 3);
        String cmd = parts[0];
        String arg = parts.length > 1 ? parts[1] : "";
        if (arg.startsWith(":")) arg = arg.substring(1);
        String trail = "";
        int ci = rest.indexOf(" :");
        if (ci >= 0) trail = rest.substring(ci + 2);
        String[] all = rest.split(" ");

        switch (cmd) {
            case "001":
                connected = true;
                status("Connected");
                if (!trail.isEmpty()) addLine(new Line(STATUS, fromNick, trail, "notice"));
                if (pass != null && !pass.isEmpty())
                    sendRaw("PRIVMSG NickServ :IDENTIFY " + pass);
                sendRaw("JOIN " + channel);
                break;
            case "002": case "003": case "004":
                if (!trail.isEmpty()) addLine(new Line(STATUS, fromNick, trail, "notice"));
                break;
            case "372": case "375": case "376":
                addLine(new Line(STATUS, fromNick, trail, "motd"));
                break;
            case "433":
                nick = nick + "_"; myNick = nick;
                sendRaw("NICK " + nick);
                break;
            case "PRIVMSG": {
                if (ignored.contains(fromNick.toLowerCase())) break;
                boolean isChan = arg.startsWith("#");
                String target = isChan ? arg
                    : isServiceNick(fromNick) ? STATUS : fromNick;
                String text = trail;
                String type = "msg";
                if (text.startsWith("\u0001ACTION ") && text.endsWith("\u0001")) {
                    text = text.substring(8, text.length() - 1); type = "action";
                }
                addLine(new Line(target, fromNick, text, type));
                if (!fromNick.equalsIgnoreCase(myNick)) {
                    if (!isChan && !isServiceNick(fromNick))
                        notifyMsg(fromNick, stripCodes(text));
                    else if (isChan && mentionsMe(text))
                        notifyMsg(fromNick + " in " + arg, stripCodes(text));
                }
                break;
            }
            case "NOTICE":
                if (arg.startsWith("#"))
                    addLine(new Line(arg, fromNick, trail, "notice"));
                else if (isServiceNick(fromNick) || fromNick.isEmpty())
                    addLine(new Line(STATUS,
                        fromNick.isEmpty() ? "KampungChat" : fromNick,
                        trail, "notice"));
                else
                    addLine(new Line(fromNick, fromNick, trail, "notice"));
                break;
            case "JOIN": {
                String ch = trail.isEmpty() ? arg : trail.split(" ")[0];
                Map<String, String> m = users.get(ch);
                if (m == null) { m = new HashMap<>(); users.put(ch, m); }
                if (!m.containsKey(fromNick)) m.put(fromNick, "");
                addLine(new Line(ch, fromNick, mask + " has joined " + ch, "join"));
                if (fromNick.equalsIgnoreCase(myNick)) {
                    sendRaw("MODE " + ch);
                    sendRaw("TOPIC " + ch);
                    sendRaw("WHO " + ch);
                }
                if (listener != null) listener.onUsers(ch);
                break;
            }
            case "PART": {
                Map<String, String> m = users.get(arg);
                if (m != null) m.remove(fromNick);
                String reason = trail.equals(arg) ? "" : trail;
                addLine(new Line(arg, fromNick,
                    mask + " has left " + arg + (reason.isEmpty() ? "" : " [" + reason + "]"), "part"));
                if (listener != null) listener.onUsers(arg);
                break;
            }
            case "KICK": {
                String kicked = all.length > 2 ? all[2] : "";
                Map<String, String> m = users.get(arg);
                if (m != null) m.remove(kicked);
                addLine(new Line(arg, fromNick,
                    "kicked " + kicked + (trail.isEmpty() ? "" : " [" + trail + "]"), "kick"));
                if (listener != null) listener.onUsers(arg);
                break;
            }
            case "QUIT":
                for (Map.Entry<String, Map<String, String>> e : users.entrySet()) {
                    if (e.getValue().remove(fromNick) != null) {
                        addLine(new Line(e.getKey(), fromNick,
                            mask + " has quit" + (trail.isEmpty() ? "" : " [" + trail + "]"), "quit"));
                        if (listener != null) listener.onUsers(e.getKey());
                    }
                }
                break;
            case "NICK":
                for (Map<String, String> m : users.values()) {
                    String p = m.remove(fromNick);
                    if (p != null) m.put(trail, p);
                }
                if (fromNick.equals(myNick)) myNick = trail;
                for (String ch : users.keySet())
                    addLine(new Line(ch, fromNick, "is now known as " + trail, "nick"));
                break;
            case "TOPIC":
                topics.put(arg, stripCodes(trail));
                topicSetBy.put(arg, fromNick + " on "
                    + new SimpleDateFormat("dd MMM yyyy HH:mm:ss", Locale.ENGLISH)
                        .format(new Date()));
                addLine(new Line(arg, fromNick, "changed topic to: " + stripCodes(trail), "mode"));
                if (listener != null) listener.onTopic(arg, stripCodes(trail));
                break;
            case "331":
                if (all.length > 2) topics.put(all[2], "");
                break;
            case "332":
                if (all.length > 2) {
                    topics.put(all[2], stripCodes(trail));
                    if (listener != null) listener.onTopic(all[2], stripCodes(trail));
                }
                break;
            case "333":
                if (all.length > 4) {
                    String setter = all[3].split("!")[0];
                    String when = new SimpleDateFormat(
                        "dd MMM yyyy HH:mm:ss", Locale.ENGLISH)
                        .format(new Date(num(all[4]) * 1000));
                    topicSetBy.put(all[2], setter + " on " + when);
                    if (listener != null)
                        listener.onTopic(all[2],
                            topics.getOrDefault(all[2], ""));
                }
                break;
            case "324":
                if (all.length > 3) {
                    StringBuilder modes = new StringBuilder(all[3].replace(":", ""));
                    for (int i = 4; i < all.length; i++)
                        modes.append(" ").append(all[i].replace(":", ""));
                    chanModes.put(all[2], modes.toString());
                    if (listener != null) listener.onTopic(all[2], topics.getOrDefault(all[2], ""));
                }
                break;
            case "367":
                if (all.length > 5) {
                    List<String[]> bl = banLists.get(all[2]);
                    if (bl == null) {
                        bl = new ArrayList<>();
                        banLists.put(all[2], bl);
                    }
                    bl.add(new String[]{all[3], all[4], all[5]});
                }
                break;
            case "368":
                if (all.length > 2 && listener != null)
                    listener.onBanList(all[2]);
                break;
            case "352":
                if (all.length > 6)
                    masks.put(all[6].toLowerCase(),
                        all[3] + "@" + all[4]);
                break;
            case "353": {
                if (all.length < 4) break;
                String ch = all[3];
                Map<String, String> m = users.get(ch);
                if (m == null) { m = new HashMap<>(); users.put(ch, m); }
                for (String name : trail.split(" ")) {
                    if (name.isEmpty()) continue;
                    String pre = "";
                    char c = name.charAt(0);
                    if ("~&@%+".indexOf(c) >= 0) { pre = String.valueOf(c); name = name.substring(1); }
                    if (!name.isEmpty()) m.put(name, pre);
                }
                if (listener != null) listener.onUsers(ch);
                break;
            }
            case "MODE": {
                String modes = rest.substring(cmd.length() + 1 + arg.length()).trim();
                if (modes.startsWith(":")) modes = modes.substring(1);
                modes = modes.replace(" :", " ");
                if (arg.startsWith("#")) {
                    applyMode(arg, modes);
                    addLine(new Line(arg, fromNick, "sets mode " + modes, "mode"));
                    sendRaw("NAMES " + arg);
                    sendRaw("MODE " + arg);
                } else {
                    addLine(new Line(STATUS, fromNick, "sets mode " + modes + " on " + arg, "mode"));
                }
                break;
            }
            case "301":
                if (all.length > 2) whoisNick = all[2];
                whoisAway = true;
                whoisBuf.append(whoisNick).append(" is away: ").append(trail).append("\n");
                break;
            case "311":
                if (all.length > 5) {
                    whoisNick = all[2];
                    whoisBuf.append(all[2]).append(" is ").append(all[3]).append("@")
                        .append(all[4]).append(" (").append(trail).append(")\n");
                }
                break;
            case "312":
                if (all.length > 3)
                    whoisBuf.append(whoisNick).append(" using ").append(all[3])
                        .append(" (").append(trail).append(")\n");
                break;
            case "313":
                whoisBuf.append(whoisNick).append(" ").append(trail).append("\n");
                break;
            case "317":
                if (all.length > 4) {
                    whoisBuf.append(whoisNick).append(" has been idle ")
                        .append(idleText(num(all[3]))).append("\n");
                    whoisBuf.append(whoisNick).append(" signed on ")
                        .append(new SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.getDefault())
                            .format(new Date(num(all[4]) * 1000))).append("\n");
                }
                break;
            case "319":
                whoisBuf.append(whoisNick).append(" on ").append(trail).append("\n");
                break;
            case "330":
                if (all.length > 3)
                    whoisBuf.append(whoisNick).append(" is logged in as ")
                        .append(all[3]).append("\n");
                break;
            case "307":
                whoisBuf.append(whoisNick).append(" ").append(trail).append("\n");
                break;
            case "338":
                if (all.length > 3)
                    whoisBuf.append(whoisNick).append(" actual host: ")
                        .append(all[3]).append("\n");
                break;
            case "378":
                whoisBuf.append(whoisNick).append(" ").append(trail).append("\n");
                break;
            case "671":
                whoisBuf.append(whoisNick).append(" ").append(trail).append("\n");
                break;
            case "276":
                whoisBuf.append(whoisNick).append(" has client certificate fingerprint ")
                    .append(trail).append("\n");
                break;
            case "275": case "310": case "320": case "335": case "379":
                whoisBuf.append(whoisNick).append(" ").append(trail).append("\n");
                break;
            case "318": {
                String info = whoisBuf.toString();
                if (listener != null) listener.onWhois(whoisNick,
                    whoisNick + (whoisAway ? " is away" : " is online")
                    + "\n" + info + "End of /WHOIS list.");
                whoisBuf.setLength(0);
                whoisAway = false;
                break;
            }
            case "401":
                if (listener != null)
                    listener.onWhois(all.length > 2 ? all[2] : "",
                        (all.length > 2 ? all[2] : "") + " is offline / no such nick");
                whoisBuf.setLength(0);
                whoisAway = false;
                break;
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }
}
