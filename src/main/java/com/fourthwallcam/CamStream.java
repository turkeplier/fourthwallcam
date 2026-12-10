package com.fourthwallcam;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.SimpleFramebuffer;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.Perspective;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ikinci kamera goruntusunu ayri bir framebuffer'a cizer, JPEG'e cevirir
 * ve sadece bu bilgisayarda (127.0.0.1) MJPEG akisi olarak sunar.
 * OBS'te Tarayici Kaynagi ile http://127.0.0.1:7240/ adresi eklenir.
 */
public final class CamStream {

    public static final int PORT = 7240;
    private static final int OUT_HEIGHT = 720;
    private static final long FRAME_INTERVAL_NS = 33_000_000L; // ~30 FPS

    private static final Logger LOGGER = LoggerFactory.getLogger("fourthwallcam");

    public static volatile String lastError = null;

    private static boolean disabled = false;
    private static boolean serverStarted = false;

    private static Framebuffer camFb;
    private static ByteBuffer readBuf;
    private static int readW;
    private static int readH;
    private static long lastFrame = 0L;

    private static boolean savedHud;
    private static boolean savedBob;
    private static Perspective savedPerspective;
    private static int savedFov;

    private static final Object LOCK = new Object();
    private static byte[] latestJpeg = null;
    private static long frameId = 0L;

    private static final AtomicBoolean encoding = new AtomicBoolean(false);
    private static final ExecutorService executor = Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "fwc-encoder");
        t.setDaemon(true);
        return t;
    });

    private CamStream() {
    }

    public static void reset() {
        disabled = false;
        lastError = null;
    }

    // ---------------------------------------------------------------- cizim

    /** Ikinci goruntu cizimine hazirlanir. false donerse bu karede cizim yapilmaz. */
    public static boolean beginSecondary(MinecraftClient client) {
        if (!FourthWallCamClient.streaming || disabled) {
            return false;
        }
        if (client.world == null || client.player == null) {
            return false;
        }

        long now = System.nanoTime();
        if (now - lastFrame < FRAME_INTERVAL_NS) {
            return false;
        }

        int ww = client.getWindow().getFramebufferWidth();
        int wh = client.getWindow().getFramebufferHeight();
        if (ww <= 0 || wh <= 0) {
            return false;
        }

        int h = OUT_HEIGHT;
        int w = Math.round(h * (float) ww / (float) wh) & ~1;
        if (w < 2) {
            return false;
        }

        try {
            if (camFb == null) {
                camFb = new SimpleFramebuffer(w, h, true, false);
            } else if (camFb.textureWidth != w || camFb.textureHeight != h) {
                camFb.resize(w, h, false);
            }
        } catch (Throwable t) {
            fail(t);
            return false;
        }

        lastFrame = now;

        GameOptions o = client.options;
        savedHud = o.hudHidden;
        savedPerspective = o.getPerspective();
        savedFov = o.getFov().getValue();
        savedBob = o.getBobView().getValue();

        o.hudHidden = true;
        o.setPerspective(Perspective.THIRD_PERSON_FRONT);
        o.getFov().setValue(FourthWallCamClient.camFov);
        o.getBobView().setValue(false);

        camFb.setClearColor(0.0f, 0.0f, 0.0f, 1.0f);
        camFb.clear(false);
        camFb.beginWrite(true);

        FourthWallCamClient.secondary = true;
        return true;
    }

    /** Cizim bitince goruntuyu okur ve oyunun ayarlarini eski haline getirir. */
    public static void endSecondary(MinecraftClient client, boolean ok) {
        try {
            if (ok && camFb != null) {
                readFrame();
            }
        } catch (Throwable t) {
            fail(t);
        } finally {
            GameOptions o = client.options;
            o.hudHidden = savedHud;
            o.setPerspective(savedPerspective);
            o.getFov().setValue(savedFov);
            o.getBobView().setValue(savedBob);
            FourthWallCamClient.secondary = false;
            client.getFramebuffer().beginWrite(true);
        }
    }

    private static void readFrame() {
        if (!encoding.compareAndSet(false, true)) {
            return; // onceki kare hala JPEG'e cevriliyor, bu kareyi atla
        }

        final int w = camFb.textureWidth;
        final int h = camFb.textureHeight;
        final byte[] rgba;

        try {
            if (readBuf == null || readW != w || readH != h) {
                readBuf = BufferUtils.createByteBuffer(w * h * 4);
                readW = w;
                readH = h;
            }
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, camFb.fbo);
            readBuf.clear();
            GL11.glReadPixels(0, 0, w, h, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, readBuf);
            rgba = new byte[w * h * 4];
            readBuf.get(rgba);
            readBuf.clear();
        } catch (Throwable t) {
            encoding.set(false);
            throw t;
        }

        executor.execute(() -> {
            try {
                byte[] jpg = JpegEncoder.encode(rgba, w, h);
                synchronized (LOCK) {
                    latestJpeg = jpg;
                    frameId++;
                    LOCK.notifyAll();
                }
            } catch (Throwable t) {
                fail(t);
            } finally {
                encoding.set(false);
            }
        });
    }

    public static void fail(Throwable t) {
        disabled = true;
        lastError = "Fourth Wall Cam hatasi: " + t.getClass().getSimpleName()
                + " (ayrinti: logs/latest.log). V ile yeniden dene.";
        LOGGER.error("Fourth Wall Cam: hata", t);
    }

    // --------------------------------------------------------------- sunucu

    public static synchronized void startServer() {
        if (serverStarted) {
            return;
        }
        try {
            ServerSocket server = new ServerSocket(PORT, 8, InetAddress.getByName("127.0.0.1"));
            Thread t = new Thread(() -> acceptLoop(server), "fwc-http");
            t.setDaemon(true);
            t.start();
            serverStarted = true;
        } catch (Exception e) {
            lastError = "Sunucu baslatilamadi (port " + PORT + " dolu olabilir)";
            LOGGER.error("Fourth Wall Cam: sunucu baslatilamadi", e);
        }
    }

    private static void acceptLoop(ServerSocket server) {
        while (true) {
            try {
                Socket s = server.accept();
                Thread c = new Thread(() -> handle(s), "fwc-client");
                c.setDaemon(true);
                c.start();
            } catch (IOException e) {
                break;
            }
        }
    }

    private static void handle(Socket s) {
        try (s) {
            s.setTcpNoDelay(true);
            BufferedReader in = new BufferedReader(
                    new InputStreamReader(s.getInputStream(), StandardCharsets.US_ASCII));
            String requestLine = in.readLine();
            if (requestLine == null) {
                return;
            }
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) {
                // basliklari atla
            }

            String path = "/";
            String[] parts = requestLine.split(" ");
            if (parts.length > 1) {
                path = parts[1];
            }

            OutputStream out = s.getOutputStream();
            if (path.startsWith("/stream")) {
                streamLoop(out);
            } else {
                String html = "<!doctype html><html><head><meta charset=\"utf-8\">"
                        + "<style>html,body{margin:0;height:100%;background:#000;overflow:hidden}"
                        + "img{width:100%;height:100%;object-fit:contain}</style></head>"
                        + "<body><img src=\"/stream\"></body></html>";
                byte[] body = html.getBytes(StandardCharsets.UTF_8);
                String head = "HTTP/1.1 200 OK\r\nContent-Type: text/html; charset=utf-8\r\n"
                        + "Content-Length: " + body.length + "\r\nConnection: close\r\n\r\n";
                out.write(head.getBytes(StandardCharsets.US_ASCII));
                out.write(body);
                out.flush();
            }
        } catch (Exception ignored) {
            // baglanti kapandi
        }
    }

    private static void streamLoop(OutputStream out) throws Exception {
        String head = "HTTP/1.1 200 OK\r\n"
                + "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n"
                + "Cache-Control: no-cache, no-store\r\nPragma: no-cache\r\n"
                + "Connection: close\r\n\r\n";
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        out.flush();

        long last = -1L;
        while (true) {
            byte[] jpg;
            synchronized (LOCK) {
                while (frameId == last) {
                    LOCK.wait(2000);
                }
                jpg = latestJpeg;
                last = frameId;
            }
            if (jpg == null) {
                continue;
            }
            String partHead = "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: "
                    + jpg.length + "\r\n\r\n";
            out.write(partHead.getBytes(StandardCharsets.US_ASCII));
            out.write(jpg);
            out.write("\r\n".getBytes(StandardCharsets.US_ASCII));
            out.flush();
        }
    }
}
