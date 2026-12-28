package com.kampungchat.app;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.os.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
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
        void onStatus(String s);
        void onWhois(String nick, String info);
    }

    public static IrcService instance;
    public static final Map<String, List<Line>> buffers = new LinkedHashMap<>();
    public static final Map<String, Map<String, String>> users = new HashMap<>();
    public static final Map<String, String> topics = new HashMap<>();
    public static final Set<String> ignored = new HashSet<>();
    public static String myNick = "";
    public static boolean connected = false;

    private Listener listener;
    private Socket socket;
    private BufferedWriter out;
    private String nick, pass;
    private boolean wantConnected = false;
    private final StringBuilder whoisBuf = new StringBuilder();
    private String whoisNick = "";

    public void setListener(Listener l) { listener = l; }

    @Override public void onCreate() {
        super.onCreate();
        instance = this;
        NotificationManager nm = getSystemService(NotificationManager.class);
        if (Build.VERSION.SDK_INT >= 26)
            nm.createNotificationChannel(new NotificationChannel(
                "irc", "Chat", NotificationManager.IMPORTANCE_LOW));
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, "irc") : new Notification.Builder(this);
        Notification n = b.setContentTitle("KampungChat")
            .setContentText("Chatroom 3 connected")
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setOngoing(true).build();
        if (Build.VERSION.SDK_INT >= 34)
            startForeground(2, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
        else startForeground(2, n);
    }

    @Override public int onStartCommand(Intent i, int f, int id) {
        if (i != null && i.hasExtra("nick")) {
            nick = i.getStringExtra("nick");
            pass = i.getStringExtra("pass");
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
                InetAddress addr = null;
                for (InetAddress a : InetAddress.getAllByName("irc.kampungchat.org")) {
                    if (a instanceof Inet4Address) { addr = a; break; }
                }
                if (addr == null) throw new UnknownHostException("No IPv4 address");
                SSLSocket ssl = (SSLSocket) SSLSocketFactory.getDefault().createSocket();
                ssl.connect(new InetSocketAddress(addr, 6697), 15000);
                ssl.startHandshake();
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
                while ((line = in.readLine()) != null) handle(line);
            } catch (Exception e) {
                lastError = e.getClass().getSimpleName() + ": " + e.getMessage();
                status("Disconnected: " + lastError);
            }
            connected = false;
            if (wantConnected) {
                status("Reconnecting in " + delay + "s... (" + lastError + ")");
                try { Thread.sleep(delay * 1000L); } catch (Exception ignored2) {}
                delay = Math.min(delay * 2, 60);
            }
        }
    }

    public synchronized void sendRaw(String s) {
        try {
            if (out != null) { out.write(s + "\r\n"); out.flush(); }
        } catch (Exception ignored2) {}
    }

    public void sendMsg(String target, String text) {
        sendRaw("PRIVMSG " + target + " :" + text);
        addLine(new Line(target, myNick, text, "msg"));
    }

    public void disconnect() {
        wantConnected = false;
        sendRaw("QUIT :KampungChat Android");
        try { if (socket != null) socket.close(); } catch (Exception ignored2) {}
        connected = false;
        stopSelf();
    }

    private void status(String s) { if (listener != null) listener.onStatus(s); }

    private void addLine(Line l) {
        synchronized (buffers) {
            List<Line> list = buffers.get(l.target);
            if (list == null) { list = new ArrayList<>(); buffers.put(l.target, list); }
            list.add(l);
            if (list.size() > 500) list.remove(0);
        }
        if (listener != null) listener.onLine(l);
    }

    private void handle(String raw) {
        if (raw.startsWith("PING")) { sendRaw("PONG" + raw.substring(4)); return; }
        String prefix = "", rest = raw;
        if (raw.startsWith(":")) {
            int sp = raw.indexOf(' ');
            prefix = raw.substring(1, sp);
            rest = raw.substring(sp + 1);
        }
        String fromNick = prefix.contains("!") ? prefix.substring(0, prefix.indexOf('!')) : prefix;
        String host = prefix.contains("@") ? prefix.substring(prefix.indexOf('@') + 1) : "";
        String[] parts = rest.split(" ", 3);
        String cmd = parts[0];
        String arg = parts.length > 1 ? parts[1] : "";
        String trail = "";
        int ci = rest.indexOf(" :");
        if (ci >= 0) trail = rest.substring(ci + 2);

        switch (cmd) {
            case "001":
                connected = true;
                status("Connected");
                if (pass != null && !pass.isEmpty())
                    sendRaw("PRIVMSG NickServ :IDENTIFY " + pass);
                sendRaw("JOIN #kampung");
                break;
            case "433":
                nick = nick + "_"; myNick = nick;
                sendRaw("NICK " + nick);
                break;
            case "PRIVMSG": {
                if (ignored.contains(fromNick.toLowerCase())) break;
                String target = arg.startsWith("#") ? arg : fromNick;
                String text = trail;
                String type = "msg";
                if (text.startsWith("\u0001ACTION ") && text.endsWith("\u0001")) {
                    text = text.substring(8, text.length() - 1); type = "action";
                }
                addLine(new Line(target, fromNick, text, type));
                break;
            }
            case "NOTICE":
                if (arg.startsWith("#"))
                    addLine(new Line(arg, fromNick, trail, "notice"));
                else if (!fromNick.isEmpty())
                    addLine(new Line(fromNick, fromNick, trail, "notice"));
                break;
            case "JOIN": {
                String ch = trail.isEmpty() ? arg : trail;
                Map<String, String> m = users.get(ch);
                if (m == null) { m = new HashMap<>(); users.put(ch, m); }
                if (!m.containsKey(fromNick)) m.put(fromNick, "");
                addLine(new Line(ch, fromNick, "joined " + ch, "join"));
                if (listener != null) listener.onUsers(ch);
                break;
            }
            case "PART": {
                Map<String, String> m = users.get(arg);
                if (m != null) m.remove(fromNick);
                addLine(new Line(arg, fromNick, "left " + arg, "part"));
                if (listener != null) listener.onUsers(arg);
                break;
            }
            case "QUIT":
                for (Map.Entry<String, Map<String, String>> e : users.entrySet()) {
                    if (e.getValue().remove(fromNick) != null) {
                        addLine(new Line(e.getKey(), fromNick, "quit (" + trail + ")", "quit"));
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
                topics.put(arg, trail);
                if (listener != null) listener.onTopic(arg, trail);
                break;
            case "332": {
                String ch = rest.split(" ")[2];
                topics.put(ch, trail);
                if (listener != null) listener.onTopic(ch, trail);
                break;
            }
            case "353": {
                String[] p = rest.split(" ");
                String ch = p[3];
                Map<String, String> m = users.get(ch);
                if (m == null) { m = new HashMap<>(); users.put(ch, m); }
                for (String name : trail.split(" ")) {
                    if (name.isEmpty()) continue;
                    String pre = "";
                    char c = name.charAt(0);
                    if ("~&@%+".indexOf(c) >= 0) { pre = String.valueOf(c); name = name.substring(1); }
                    m.put(name, pre);
                }
                if (listener != null) listener.onUsers(ch);
                break;
            }
            case "MODE":
                if (arg.startsWith("#")) sendRaw("NAMES " + arg);
                break;
            case "311": case "312": case "313": case "317": case "319": case "330": case "378":
                whoisNick = rest.split(" ")[2];
                whoisBuf.append(trail.isEmpty() ? rest : trail).append("\n");
                break;
            case "318":
                if (listener != null) listener.onWhois(whoisNick, whoisBuf.toString());
                whoisBuf.setLength(0);
                break;
            case "401":
                if (listener != null) listener.onWhois(rest.split(" ")[2], "No such nick");
                break;
        }
    }

    @Override public IBinder onBind(Intent i) { return null; }
    @Override public void onDestroy() { instance = null; super.onDestroy(); }
}
