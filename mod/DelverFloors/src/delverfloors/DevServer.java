package delverfloors;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.utils.ScreenUtils;
import com.interrupt.dungeoneer.entities.Player;
import com.interrupt.dungeoneer.game.Game;
import com.interrupt.dungeoneer.game.Options;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.lwjgl.opengl.GL11;

import java.io.File;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * For testing: plain GET requests on 127.0.0.1:DELVERFLOORS_PORT (47830 when not set). Each request is a job done
 * between frames on the game's thread, before the game runs the frame. Places are local to a floor's half (A, B,
 * C...), so the same numbers name the same spot on any floor. Answers are JSON.
 *
 *   /status                                  where the player is, the frame rate, how many crossings
 *   /place?floor=A&x=5.5&y=8&feet=&bearing=90&pitch=0
 *                                            stands the player there (feet: the floor's height when left out),
 *                                            looking that way (bearing 0 east, 90 south; pitch above level
 *                                            positive), and holds that look until the next /place; with
 *                                            hold=1 it also keeps the player still at that height, in the air too
 *   /shot?name=N&frames=6                    after that many frames, saves the screen to <shots>/N.png
 *   /auto?on=0|1                             moving the player between floors at the crossing heights, off or on
 *   /cross?dir=down|up                       moves the player into the floor below's (or above's) half now, as a
 *                                            crossing does
 *   /walk?dx=1&dy=0&speed=0.05&seconds=8&name=N
 *                                            walks the player that way (speed in tiles a 60th of a second; 0 to
 *                                            stand, as for a fall) and watches every frame; at each crossing it saves
 *                                            the frame two before (N-c1-0), the one before (N-c1-1) and the one after
 *                                            (N-c1-2), and measures how much each differs from the one before. It
 *                                            stops 10 frames after the first crossing (crossings=2: the second).
 *   /walk?route=25.5,8;25.5,12;12,12&speed=0.05&seconds=30&name=N
 *                                            walks to each local place in turn, facing the way it walks, and stops
 *                                            10 frames after the last
 *   /walk?...&marks=-5.15,-2.15              also saves and measures the frames where the feet pass those heights,
 *                                            as at a crossing (N-m1-0/1/2): with /auto?on=0, the same walk without
 *                                            crossing, to compare with one that crosses there
 *   /diff?a=N&b=M                            how much two saved pictures differ
 *   /fps?seconds=4                           the frame rate over that time
 *   /other?on=0|1&reach=2                    drawing the other floors, off or on, and only those at most reach
 *                                            floors away (to measure what each costs)
 *   /limit?fps=60                            caps the frame rate (0: no cap)
 */
final class DevServer {
    static final int PORT = Main.number(System.getenv("DELVERFLOORS_PORT"), 47830);
    static final String SHOTS = System.getenv("DELVERFLOORS_SHOTS") != null ? System.getenv("DELVERFLOORS_SHOTS") : "../shots";

    private final Main main;
    private final ConcurrentLinkedQueue<Job> jobs = new ConcurrentLinkedQueue<Job>();
    private Job current;

    private DevServer(Main main) {
        this.main = main;
    }

    static DevServer start(Main main) {
        try {
            final DevServer dev = new DevServer(main);
            HttpServer server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), PORT), 0);
            server.createContext("/", new HttpHandler() {
                @Override
                public void handle(HttpExchange exchange) {
                    dev.answer(exchange);
                }
            });
            server.start();
            new File(SHOTS).mkdirs();
            Main.log("dev server on 127.0.0.1:" + PORT + ", pictures to " + new File(SHOTS).getAbsolutePath());
            return dev;
        } catch (Throwable problem) {
            Main.log("the dev server could not start: " + problem);
            return null;
        }
    }

    private abstract static class Job {
        final Map<String, String> ask;
        final CountDownLatch done = new CountDownLatch(1);
        int frame;
        String body = "{}";
        int status = 200;

        Job(Map<String, String> ask) {
            this.ask = ask;
        }

        /** Called once a frame until it says it is done. */
        abstract boolean step(Game game) throws Exception;

        float f(String name, float otherwise) {
            String v = ask.get(name);
            return v == null || v.isEmpty() ? otherwise : Float.parseFloat(v);
        }

        String s(String name, String otherwise) {
            String v = ask.get(name);
            return v == null || v.isEmpty() ? otherwise : v;
        }

        /** A floor, by letter (A is the top) or number (0 is the top). */
        int floor(String name) {
            String v = s(name, "A").trim().toUpperCase(Locale.ROOT);
            int k = Character.isDigit(v.charAt(0)) ? Integer.parseInt(v) : v.charAt(0) - 'A';
            return Math.max(0, Math.min(Tower.FLOORS - 1, k));
        }
    }

    private void answer(HttpExchange exchange) {
        try {
            Map<String, String> ask = query(exchange.getRequestURI().getRawQuery());
            Job job = jobFor(exchange.getRequestURI().getPath(), ask);
            if (job == null) {
                send(exchange, 404, "{\"error\":\"unknown request\"}");
                return;
            }
            jobs.add(job);
            if (!job.done.await(120, TimeUnit.SECONDS)) {
                send(exchange, 504, "{\"error\":\"the game did not answer in time (not in the tower yet?)\"}");
                return;
            }
            send(exchange, job.status, job.body);
        } catch (Throwable problem) {
            try {
                send(exchange, 500, "{\"error\":" + quote(String.valueOf(problem)) + "}");
            } catch (Throwable ignored) {
                // The asker went away.
            }
        }
    }

    private static void send(HttpExchange exchange, int status, String text) throws Exception {
        byte[] body = text.getBytes("UTF-8");
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, body.length);
        OutputStream out = exchange.getResponseBody();
        out.write(body);
        out.close();
    }

    private static Map<String, String> query(String raw) throws Exception {
        Map<String, String> ask = new HashMap<String, String>();
        if (raw == null) return ask;
        for (String part : raw.split("&")) {
            int eq = part.indexOf('=');
            if (eq < 0) ask.put(URLDecoder.decode(part, "UTF-8"), "");
            else ask.put(URLDecoder.decode(part.substring(0, eq), "UTF-8"), URLDecoder.decode(part.substring(eq + 1), "UTF-8"));
        }
        return ask;
    }

    /** Called once a frame. Jobs wait while the tower is not being played. */
    void everyFrame() {
        Game game = Main.playing();
        if (game == null || main.tower == null || game.level != main.tower) return;
        if (current == null) current = jobs.poll();
        if (current == null) return;
        Job job = current;
        boolean finished;
        try {
            finished = job.step(game);
            job.frame++;
        } catch (Throwable problem) {
            job.status = 500;
            job.body = "{\"error\":" + quote(String.valueOf(problem)) + "}";
            problem.printStackTrace();
            finished = true;
        }
        if (finished) {
            current = null;
            job.done.countDown();
        }
    }

    private Job jobFor(String path, Map<String, String> ask) {
        if (path.equals("/status")) return new Job(ask) {
            boolean step(Game game) {
                body = status(game);
                return true;
            }
        };
        if (path.equals("/place")) return new Job(ask) {
            boolean step(Game game) {
                main.walking = false;
                if (!ask.containsKey("floor") && ask.containsKey("half")) ask.put("floor", ask.get("half"));
                main.place(game.player, floor("floor"), f("x", 5.5f), f("y", 8f), f("feet", Float.NaN), f("bearing", 0f), f("pitch", 0f),
                        "1".equals(s("hold", "0")));
                body = status(game);
                return true;
            }
        };
        if (path.equals("/shot")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                if (frame < (int) f("frames", 6)) return false;
                Pixmap picture = screen();
                String file = save(picture, s("name", "shot"));
                picture.dispose();
                body = "{\"file\":" + quote(file) + ",\"player\":" + quote(Main.where(game.player)) + "}";
                return true;
            }
        };
        if (path.equals("/auto")) return new Job(ask) {
            boolean step(Game game) {
                main.autoCross = !"0".equals(s("on", "1"));
                body = "{\"auto\":" + main.autoCross + "}";
                return true;
            }
        };
        if (path.equals("/cross")) return new Job(ask) {
            boolean step(Game game) {
                int from = Tower.regionOf(game.player.x);
                String dir = s("dir", from < Tower.FLOORS - 1 ? "down" : "up");
                int moved = main.crossIfDue(game.player, dir.equals("up") ? -1 : 1);
                body = "{\"crossing\":" + (moved == 0 ? "null" : quote(main.lastCrossing)) + "}";
                return true;
            }
        };
        if (path.equals("/walk")) return new Walk(ask);
        if (path.equals("/other")) return new Job(ask) {
            boolean step(Game game) {
                FloorsProgram.drawOther = !"0".equals(s("on", "1"));
                FloorsProgram.reach = (int) f("reach", 99f);
                body = "{\"drawOther\":" + FloorsProgram.drawOther + ",\"reach\":" + FloorsProgram.reach + "}";
                return true;
            }
        };
        if (path.equals("/limit")) return new Job(ask) {
            boolean step(Game game) throws Exception {
                // The game sets its frame cap once, at the start; the window's settings hold it and are read every frame.
                java.lang.reflect.Field config = Gdx.graphics.getClass().getDeclaredField("config");
                config.setAccessible(true);
                Object settings = config.get(Gdx.graphics);
                int fps = (int) f("fps", 0f);
                settings.getClass().getField("foregroundFPS").setInt(settings, fps);
                settings.getClass().getField("backgroundFPS").setInt(settings, fps);
                body = "{\"fpsLimit\":" + fps + "}";
                return true;
            }
        };
        if (path.equals("/diff")) return new Job(ask) {
            boolean step(Game game) {
                Pixmap a = new Pixmap(Gdx.files.absolute(new File(SHOTS, s("a", "a") + ".png").getAbsolutePath()));
                Pixmap b = new Pixmap(Gdx.files.absolute(new File(SHOTS, s("b", "b") + ".png").getAbsolutePath()));
                body = difference(a, b);
                a.dispose();
                b.dispose();
                return true;
            }
        };
        if (path.equals("/fps")) return new Job(ask) {
            float time;
            int frames;
            float slowest;

            boolean step(Game game) {
                if (frame > 0) {
                    float delta = Gdx.graphics.getRawDeltaTime();
                    time += delta;
                    frames++;
                    slowest = Math.max(slowest, delta);
                }
                if (time < f("seconds", 4f)) return false;
                body = String.format(Locale.ROOT, "{\"frames\":%d,\"seconds\":%.3f,\"fps\":%.1f,\"averageMs\":%.3f,\"slowestMs\":%.2f,"
                                + "\"otherFloors\":\"%s\",\"otherFloorPieces\":%d,\"otherFloorCpuMs\":%.3f,\"fpsLimit\":%d,\"vsync\":%b,\"window\":\"%dx%d\"}",
                        frames, time, frames / time, 1000f * time / frames, 1000f * slowest, FloorsProgram.otherFloors, FloorsProgram.otherPieces,
                        FloorsProgram.otherMillis,
                        Options.instance.fpsLimit, Options.instance.vsyncEnabled, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
                return true;
            }
        };
        return null;
    }

    /** Walks (or stands, for a fall), along a route if given, and watches every frame for crossings. */
    private final class Walk extends Job {
        Pixmap older, last;
        String olderAt, lastAt;
        float olderFeet = Float.NaN, lastFeet = Float.NaN;
        float[][] route;
        float[] marks;
        int waypoint, seen, found, wanted, afterFrames = -1;
        final StringBuilder results = new StringBuilder();
        float time;

        Walk(Map<String, String> ask) {
            super(ask);
        }

        boolean step(Game game) throws Exception {
            Player player = game.player;
            if (frame == 0) {
                main.holdPlace = false;
                seen = main.crossings;
                String heights = s("marks", "");
                if (!heights.isEmpty()) {
                    String[] parts = heights.split(",");
                    marks = new float[parts.length];
                    for (int i = 0; i < parts.length; i++) marks[i] = Float.parseFloat(parts[i].trim());
                }
                String places = s("route", "");
                if (!places.isEmpty()) {
                    String[] parts = places.split(";");
                    route = new float[parts.length][];
                    for (int i = 0; i < parts.length; i++) {
                        String[] xy = parts[i].split(",");
                        route[i] = new float[] {Float.parseFloat(xy[0].trim()), Float.parseFloat(xy[1].trim())};
                    }
                    wanted = (int) f("crossings", 99f);
                    steer(player);
                } else {
                    float dx = f("dx", 1f), dy = f("dy", 0f), speed = f("speed", 0.05f);
                    float length = (float) Math.sqrt(dx * dx + dy * dy);
                    main.walkXa = length == 0f ? 0f : dx / length * speed;
                    main.walkYa = length == 0f ? 0f : dy / length * speed;
                    main.walking = speed > 0f;
                    wanted = (int) f("crossings", 1f);
                }
                return false;
            }
            time += Gdx.graphics.getRawDeltaTime();
            // What is on screen now is the last frame, drawn with the player where they are now.
            Pixmap now = screen();
            String nowAt = Main.where(player);
            long frameId = Gdx.graphics.getFrameId();
            if (main.crossings > seen) {
                if (main.crossedOnFrame == frameId - 1 && last != null && older != null) {
                    found++;
                    String name = s("name", "walk") + "-c" + found;
                    save(older, name + "-0");
                    save(last, name + "-1");
                    save(now, name + "-2");
                    if (results.length() > 0) results.append(',');
                    results.append("{\"crossing\":").append(quote(main.lastCrossing))
                            .append(",\"pictures\":").append(quote(name + "-0/1/2"))
                            .append(",\"frames\":[").append(quote(olderAt)).append(',').append(quote(lastAt)).append(',').append(quote(nowAt)).append(']')
                            .append(",\"beforeCrossing\":").append(difference(older, last))
                            .append(",\"acrossCrossing\":").append(difference(last, now)).append('}');
                }
                seen = main.crossings;
                if (found >= wanted) afterFrames = 0;
            }
            // Heights to mark (for walks with crossing off, to compare with walks that cross there): the same frames
            // as a crossing would save, from the moment a crossing there would have happened.
            if (marks != null && older != null && last != null) {
                for (float mark : marks) {
                    if ((olderFeet - mark) * (lastFeet - mark) >= 0f) continue;
                    found++;
                    String name = s("name", "walk") + "-m" + found;
                    save(older, name + "-0");
                    save(last, name + "-1");
                    save(now, name + "-2");
                    if (results.length() > 0) results.append(',');
                    results.append("{\"passedHeight\":").append(mark)
                            .append(",\"pictures\":").append(quote(name + "-0/1/2"))
                            .append(",\"frames\":[").append(quote(olderAt)).append(',').append(quote(lastAt)).append(',').append(quote(nowAt)).append(']')
                            .append(",\"beforeIt\":").append(difference(older, last))
                            .append(",\"acrossIt\":").append(difference(last, now)).append('}');
                    if (found >= wanted) afterFrames = 0;
                }
            }
            if (older != null) older.dispose();
            older = last;
            olderAt = lastAt;
            olderFeet = lastFeet;
            last = now;
            lastAt = nowAt;
            lastFeet = player.z - 0.5f;
            if (route != null && waypoint < route.length) {
                steer(player);
                if (waypoint >= route.length) afterFrames = 0;
            }
            boolean over = time > f("seconds", 8f) || (afterFrames >= 0 && ++afterFrames > 10);
            if (!over) return false;
            main.walking = false;
            player.xa = 0f;
            player.ya = 0f;
            if (older != null) older.dispose();
            if (last != null) last.dispose();
            body = "{\"crossings\":[" + results + "],\"end\":" + quote(Main.where(player))
                    + (route != null ? ",\"routeFinished\":" + (waypoint >= route.length) : "") + ",\"seconds\":" + String.format(Locale.ROOT, "%.2f", time) + "}";
            return true;
        }

        /** Heads for the next place on the route (local to whichever floor the player is on), facing that way. */
        private void steer(Player player) {
            int floor = Tower.regionOf(player.x);
            float lx = player.x - floor * Tower.OFFSET, ly = player.y;
            float speed = f("speed", 0.05f);
            while (waypoint < route.length) {
                float dx = route[waypoint][0] - lx, dy = route[waypoint][1] - ly;
                float d = (float) Math.sqrt(dx * dx + dy * dy);
                if (d < 0.2f) {
                    waypoint++;
                    continue;
                }
                main.walkXa = dx / d * speed;
                main.walkYa = dy / d * speed;
                main.walking = true;
                main.heldRot = Main.rotFor((float) Math.toDegrees(Math.atan2(dy, dx)));
                return;
            }
            main.walking = false;
        }
    }

    private String status(Game game) {
        Player player = game.player;
        int floor = Tower.regionOf(player.x);
        return String.format(Locale.ROOT, "{\"floor\":\"%s\",\"floors\":%d,\"local\":[%.3f,%.3f],\"feet\":%.3f,\"x\":%.3f,\"y\":%.3f,\"rot\":%.4f,\"yrot\":%.4f,"
                        + "\"moving\":[%.4f,%.4f,%.4f],\"auto\":%b,\"crossings\":%d,\"lastCrossing\":%s,\"fps\":%d,\"frame\":%d,"
                        + "\"otherFloors\":\"%s\",\"otherFloorPieces\":%d,\"chunks\":%d}",
                Tower.letter(floor), Tower.FLOORS, player.x - floor * Tower.OFFSET, player.y, player.z - 0.5f, player.x, player.y, player.rot, player.yrot,
                player.xa, player.ya, player.za, main.autoCross, main.crossings, quote(main.lastCrossing), Gdx.graphics.getFramesPerSecond(),
                Gdx.graphics.getFrameId(), FloorsProgram.otherFloors, FloorsProgram.otherPieces,
                com.interrupt.dungeoneer.GameManager.renderer.chunks == null ? -1 : com.interrupt.dungeoneer.GameManager.renderer.chunks.size);
    }

    /** The last frame shown (the front buffer): read before the game draws the next one. */
    private static Pixmap screen() {
        GL11.glReadBuffer(GL11.GL_FRONT);
        try {
            return ScreenUtils.getFrameBufferPixmap(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
        } finally {
            GL11.glReadBuffer(GL11.GL_BACK);
        }
    }

    /** Saves a picture read from the screen (bottom row first) the right way up. */
    private static String save(Pixmap picture, String name) {
        int w = picture.getWidth(), h = picture.getHeight();
        Pixmap upright = new Pixmap(w, h, Pixmap.Format.RGBA8888);
        ByteBuffer from = picture.getPixels(), to = upright.getPixels();
        byte[] row = new byte[w * 4];
        for (int y = 0; y < h; y++) {
            from.position((h - 1 - y) * w * 4);
            from.get(row);
            to.position(y * w * 4);
            to.put(row);
        }
        from.position(0);
        to.position(0);
        File file = new File(SHOTS, name + ".png");
        FileHandle handle = Gdx.files.absolute(file.getAbsolutePath());
        PixmapIO.writePNG(handle, upright);
        upright.dispose();
        return file.getAbsolutePath();
    }

    /** How much two pictures of the same size differ: the mean difference of a colour (0 to 255), and the share of pixels that differ by more than 24 in any colour. */
    static String difference(Pixmap a, Pixmap b) {
        if (a.getWidth() != b.getWidth() || a.getHeight() != b.getHeight()) return "{\"error\":\"the pictures are not the same size\"}";
        ByteBuffer x = a.getPixels(), y = b.getPixels();
        int n = a.getWidth() * a.getHeight();
        boolean fourA = a.getFormat() == Pixmap.Format.RGBA8888, fourB = b.getFormat() == Pixmap.Format.RGBA8888;
        long sum = 0;
        int differing = 0;
        for (int i = 0; i < n; i++) {
            int worst = 0;
            for (int c = 0; c < 3; c++) {
                int p = x.get(i * (fourA ? 4 : 3) + c) & 0xff, q = y.get(i * (fourB ? 4 : 3) + c) & 0xff;
                int d = Math.abs(p - q);
                sum += d;
                if (d > worst) worst = d;
            }
            if (worst > 24) differing++;
        }
        return String.format(Locale.ROOT, "{\"meanDifference\":%.3f,\"pixelsDiffering\":\"%.3f%%\"}", sum / (3.0 * n), 100.0 * differing / n);
    }

    static String quote(String text) {
        if (text == null) return "null";
        StringBuilder out = new StringBuilder("\"");
        for (char c : text.toCharArray()) {
            if (c == '"' || c == '\\') out.append('\\').append(c);
            else if (c < 32) out.append(' ');
            else out.append(c);
        }
        return out.append('"').toString();
    }
}
