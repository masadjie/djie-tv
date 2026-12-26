package com.kaca.launcher;

import android.content.Context;
import android.content.Intent;
import android.net.ConnectivityManager;
import android.net.LinkProperties;
import android.net.Network;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import android.system.StructPollfd;
import android.util.Log;
import java.io.DataInputStream;
import java.io.FileDescriptor;
import java.io.IOException;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.Arrays;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import javax.net.ssl.SSLParameters;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Pemblokir iklan. Hanya pertanyaan alamat situs (DNS) yang melewati layanan ini; pertanyaan itu
 * diteruskan terenkripsi ke AdGuard DNS, yang menolak alamat iklan dan pelacak. Isi tontonan tidak
 * pernah lewat sini, dan tidak ada yang dicatat.
 */
public final class Shield extends VpnService {
    static final String SERVER = "dns.adguard-dns.com";
    private static final String[] AT = {"94.140.14.14", "94.140.15.15"};
    private static final String OFF = "mati", ME = "10.111.222.1", DNS = "10.111.222.2";
    private static final int MTU = 8000;

    static volatile boolean running;
    /** Alamat iklan dan pelacak yang ditolak sejak pemblokir menyala. */
    static final AtomicInteger blocked = new AtomicInteger();

    private Work work;

    /** Menyamakan layanan dengan pilihan pengguna. Izin VPN tidak diminta di sini. */
    static void update(Context c, boolean on) {
        try {
            if (on && !running && prepare(c) == null) c.startService(new Intent(c, Shield.class));
            else if (!on && running) c.startService(new Intent(c, Shield.class).setAction(OFF));
        } catch (RuntimeException e) { Log.w("Serambi", "Pemblokir iklan", e); }
    }

    /** Server DNS pribadi yang dipasang di setelan TV, atau null. Bila ada, Android melewati layanan ini. */
    static String system(Context c) {
        ConnectivityManager m = c.getSystemService(ConnectivityManager.class);
        for (Network n : m.getAllNetworks()) {
            LinkProperties p = m.getLinkProperties(n);
            if (p != null && p.getPrivateDnsServerName() != null) return p.getPrivateDnsServerName();
        }
        return null;
    }

    @Override public int onStartCommand(Intent i, int flags, int id) {
        if (i != null && OFF.equals(i.getAction()) || !new Store(this).shield()) { finish(); return START_NOT_STICKY; }
        if (work == null) {
            try {
                Builder b = new Builder().setSession("Djie TV").setMtu(MTU).setBlocking(false)
                        .addAddress(ME, 32).addDnsServer(DNS).addRoute(DNS, 32)
                        .allowFamily(OsConstants.AF_INET).allowFamily(OsConstants.AF_INET6);
                if (Build.VERSION.SDK_INT >= 29) b.setMetered(false);
                ParcelFileDescriptor t = b.establish();
                if (t == null) { finish(); return START_NOT_STICKY; }
                blocked.set(0);
                work = new Work(t);
                work.start();
                running = true;
            } catch (Exception e) { Log.w("Serambi", "Pemblokir iklan gagal menyala", e); finish(); return START_NOT_STICKY; }
        }
        return START_STICKY;
    }

    private void finish() {
        running = false;
        if (work != null) work.quit();
        work = null;
        stopSelf();
    }

    /** Pengguna mematikannya dari setelan VPN Android, atau aplikasi VPN lain mengambil alih. */
    @Override public void onRevoke() {
        new Store(this).setShield(false);
        finish();
    }

    @Override public void onDestroy() {
        running = false;
        if (work != null) work.quit();
        work = null;
    }

    /** Satu pertanyaan yang menunggu jawaban. */
    private static final class Ask {
        byte[] ip, body;
        int port, id;
        long at;
        boolean again;
    }

    private final class Work {
        private final ParcelFileDescriptor tun;
        private final FileDescriptor wake, bell;
        private final LinkedBlockingQueue<Ask> queue = new LinkedBlockingQueue<>(256);
        /** Dikunci: diisi pengirim, dikosongkan penerima. */
        private final Map<Integer, Ask> waiting = new LinkedHashMap<>();
        private volatile boolean stop;
        private volatile SSLSocket line;
        private volatile DatagramSocket plain;
        private long retry;
        private int next = new java.util.Random().nextInt(65536), pick;

        Work(ParcelFileDescriptor t) throws ErrnoException {
            tun = t;
            FileDescriptor[] p = Os.pipe();
            wake = p[0];
            bell = p[1];
        }

        void start() {
            new Thread(this::listen, "Iklan: baca").start();
            new Thread(this::send, "Iklan: kirim").start();
        }

        void quit() {
            stop = true;
            try { Os.write(bell, new byte[1], 0, 1); } catch (Exception ignored) { }
            // Menutup TLS ikut mengirim data, jadi tidak boleh di utas utama.
            new Thread(() -> {
                hang(line);
                DatagramSocket d = plain;
                if (d != null) d.close();
            }, "Iklan: tutup").start();
        }

        /** Membaca paket dari Android; hanya UDP ke pintu 53 yang diladeni. */
        private void listen() {
            byte[] b = new byte[MTU];
            StructPollfd in = new StructPollfd(), out = new StructPollfd();
            in.fd = tun.getFileDescriptor();
            out.fd = wake;
            in.events = out.events = (short) OsConstants.POLLIN;
            try {
                while (!stop) {
                    Os.poll(new StructPollfd[]{in, out}, -1);
                    if (stop || out.revents != 0) break;
                    int n;
                    try { n = Os.read(in.fd, b, 0, b.length); } catch (ErrnoException e) { if (e.errno == OsConstants.EAGAIN || e.errno == OsConstants.EINTR) continue; throw e; }
                    Ask a = parse(b, n);
                    if (a != null) queue.offer(a);
                }
            } catch (Exception e) { if (!stop) Log.w("Serambi", "Pemblokir iklan berhenti", e); } finally {
                stop = true;
                try { tun.close(); } catch (IOException ignored) { }
                try { Os.close(wake); Os.close(bell); } catch (ErrnoException ignored) { }
            }
        }

        private Ask parse(byte[] b, int n) {
            if (n < 40 || (b[0] >> 4) != 4) return null;
            int h = (b[0] & 15) * 4;
            if (h < 20 || b[9] != 17 || n < h + 20 || at(b, h + 2) != 53) return null;
            int len = Math.min(at(b, h + 4), n - h);
            if (len < 20) return null;
            Ask a = new Ask();
            a.ip = Arrays.copyOfRange(b, 12, 16);
            a.port = at(b, h);
            a.body = Arrays.copyOfRange(b, h + 8, h + len);
            a.id = at(a.body, 0);
            a.at = System.nanoTime();
            return a;
        }

        private void send() {
            while (!stop) {
                Ask a;
                try { a = queue.poll(2, TimeUnit.SECONDS); } catch (InterruptedException e) { return; }
                stale();
                if (a == null) continue;
                int id;
                synchronized (waiting) {
                    id = next = next + 1 & 0xFFFF;
                    waiting.put(id, a);
                }
                a.body[0] = (byte) (id >> 8);
                a.body[1] = (byte) id;
                try {
                    if (!secure(a.body)) plain(a.body);
                } catch (Exception e) { if (!stop) Log.i("Serambi", "DNS belum tersambung: " + e); }
            }
        }

        /** Sambungan yang diam (misalnya sesudah TV tidur) diputus, dan pertanyaannya dikirim sekali lagi. */
        private void stale() {
            long now = System.nanoTime();
            boolean dead = false;
            synchronized (waiting) {
                for (Iterator<Ask> i = waiting.values().iterator(); i.hasNext(); ) {
                    Ask a = i.next();
                    if (now - a.at < 2_000_000_000L) continue;
                    dead = true;
                    i.remove();
                    if (!a.again && now - a.at < 5_000_000_000L) { a.again = true; a.at = now; queue.offer(a); }
                }
            }
            if (dead) { hang(line); line = null; }
        }

        private boolean secure(byte[] q) {
            byte[] m = new byte[q.length + 2];
            m[0] = (byte) (q.length >> 8);
            m[1] = (byte) q.length;
            System.arraycopy(q, 0, m, 2, q.length);
            for (int go = 0; go < 2 && !stop; go++) {
                SSLSocket s = line;
                if (s == null) {
                    if (System.nanoTime() < retry) return false;
                    s = connect();
                    // Pintu 853 tertutup di jaringan ini: pakai DNS biasa dulu, coba lagi semenit kemudian.
                    if (s == null) { retry = System.nanoTime() + 60_000_000_000L; return false; }
                }
                try { s.getOutputStream().write(m); return true; } catch (IOException e) { hang(s); line = null; }
            }
            return false;
        }

        private SSLSocket connect() {
            for (int i = 0; i < AT.length && !stop; i++) {
                Socket raw = new Socket();
                try {
                    raw.bind(new InetSocketAddress(0));
                    if (!protect(raw)) throw new IOException("tidak bisa dikecualikan");
                    raw.connect(new InetSocketAddress(InetAddress.getByName(AT[pick]), 853), 2500);
                    raw.setSoTimeout(4000);
                    raw.setTcpNoDelay(true);
                    SSLSocket s = (SSLSocket) ((SSLSocketFactory) SSLSocketFactory.getDefault()).createSocket(raw, SERVER, 853, true);
                    SSLParameters p = s.getSSLParameters();
                    p.setEndpointIdentificationAlgorithm("HTTPS");
                    s.setSSLParameters(p);
                    s.startHandshake();
                    s.setSoTimeout(0);
                    line = s;
                    new Thread(() -> receive(s), "Iklan: terima").start();
                    return s;
                } catch (Exception e) {
                    if (!stop) Log.i("Serambi", "AdGuard " + AT[pick] + ": " + e);
                    hang(raw);
                    pick = (pick + 1) % AT.length;
                }
            }
            return null;
        }

        private void receive(SSLSocket s) {
            try {
                DataInputStream in = new DataInputStream(s.getInputStream());
                while (!stop) {
                    byte[] m = new byte[in.readUnsignedShort()];
                    in.readFully(m);
                    answer(m, m.length);
                }
            } catch (IOException ignored) { } finally { hang(s); if (line == s) line = null; }
        }

        private void plain(byte[] q) throws IOException {
            DatagramSocket d = plain;
            if (d == null || d.isClosed()) {
                DatagramSocket n = d = new DatagramSocket();
                if (!protect(n)) { n.close(); throw new IOException("tidak bisa dikecualikan"); }
                plain = n;
                new Thread(() -> {
                    byte[] b = new byte[4096];
                    try { while (!stop) { DatagramPacket p = new DatagramPacket(b, b.length); n.receive(p); if (from(p)) answer(b, p.getLength()); } } catch (IOException ignored) { } finally { n.close(); }
                }, "Iklan: terima biasa").start();
            }
            d.send(new DatagramPacket(q, q.length, InetAddress.getByName(AT[pick]), 53));
        }

        private boolean from(DatagramPacket p) { return p.getPort() == 53 && Arrays.asList(AT).contains(p.getAddress().getHostAddress()); }

        private void answer(byte[] m, int n) {
            if (n < 12) return;
            Ask a;
            synchronized (waiting) { a = waiting.remove(at(m, 0)); }
            if (a == null || stop) return;
            m[0] = (byte) (a.id >> 8);
            m[1] = (byte) a.id;
            if (refused(m, n)) blocked.incrementAndGet();
            // Jawaban yang terlalu panjang untuk satu paket ditandai terpotong.
            if (n > MTU - 28) { m[2] |= 2; m[6] = m[7] = m[8] = m[9] = m[10] = m[11] = 0; n = 12; m[4] = m[5] = 0; }
            byte[] p = new byte[28 + n];
            p[0] = 0x45;
            put(p, 2, p.length);
            p[6] = 0x40;
            p[8] = 64;
            p[9] = 17;
            System.arraycopy(new byte[]{10, 111, (byte) 222, 2}, 0, p, 12, 4);
            System.arraycopy(a.ip, 0, p, 16, 4);
            int sum = 0;
            for (int i = 0; i < 20; i += 2) sum += at(p, i);
            while (sum >> 16 != 0) sum = (sum & 0xFFFF) + (sum >> 16);
            put(p, 10, ~sum);
            put(p, 20, 53);
            put(p, 22, a.port);
            put(p, 24, 8 + n);
            System.arraycopy(m, 0, p, 28, n);
            try { Os.write(tun.getFileDescriptor(), p, 0, p.length); } catch (Exception e) { if (!stop) Log.i("Serambi", "Jawaban DNS tidak terkirim: " + e); }
        }

        /** AdGuard menjawab 0.0.0.0 untuk alamat yang diblokir. */
        private boolean refused(byte[] m, int n) {
            if (at(m, 4) != 1 || at(m, 6) < 1) return false;
            int i = 12;
            while (i < n && m[i] != 0) i += (m[i] & 0xFF) + 1;
            i += 5;
            if (i >= n) return false;
            if ((m[i] & 0xC0) == 0xC0) i += 2; else { while (i < n && m[i] != 0) i += (m[i] & 0xFF) + 1; i++; }
            return i + 14 <= n && at(m, i) == 1 && at(m, i + 8) == 4 && at(m, i + 10) == 0 && at(m, i + 12) == 0;
        }
    }

    private static void hang(Socket s) { try { if (s != null) s.close(); } catch (IOException | RuntimeException ignored) { } }
    private static int at(byte[] b, int i) { return (b[i] & 0xFF) << 8 | b[i + 1] & 0xFF; }
    private static void put(byte[] b, int i, int v) { b[i] = (byte) (v >> 8); b[i + 1] = (byte) v; }
}
