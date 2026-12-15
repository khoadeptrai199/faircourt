package com.faircourt.auth;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Stand-in for player-service in the signup tests (a JDK HttpServer started in the test, like the other service
 * tests): answers {@code POST /internal/v1/players/members} with one profile per user id, like the real route.
 */
final class SignupPlayerStub {

    private static final Pattern USER_ID = Pattern.compile("\"userId\":\"([^\"]+)\"");
    private static final Pattern DISPLAY_NAME = Pattern.compile("\"displayName\":\"([^\"]*)\"");

    private HttpServer server;
    private final int fixedPort;
    final List<String> bodies = new CopyOnWriteArrayList<>();
    private final Map<String, UUID> profiles = new ConcurrentHashMap<>();
    volatile int failStatus;
    private volatile boolean down;
    /** Runs while a members call is being answered. */
    volatile Runnable onMembers;

    SignupPlayerStub() {
        start(0);
        fixedPort = server.getAddress().getPort();
    }

    private void start(int bindPort) {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", bindPort), 0);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        server.createContext("/", this::handle);
        server.setExecutor(Executors.newCachedThreadPool());
        server.start();
    }

    void down() {
        server.stop(0);
        down = true;
    }

    void up() {
        if (down) {
            start(fixedPort);
            down = false;
        }
    }

    void reset() {
        up();
        failStatus = 0;
        bodies.clear();
        profiles.clear();
        onMembers = null;
    }

    String url() {
        return "http://127.0.0.1:" + fixedPort;
    }

    private void handle(HttpExchange exchange) throws IOException {
        String path = exchange.getRequestURI().getPath();
        String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        bodies.add(request);
        int status = 200;
        String body;
        if (failStatus != 0) {
            status = failStatus;
            body = "{}";
        } else if (path.equals("/internal/v1/players/members")) {
            Matcher m = USER_ID.matcher(request);
            String user = m.find() ? m.group(1) : "";
            UUID id = profiles.computeIfAbsent(user, k -> UUID.randomUUID());
            Matcher n = DISPLAY_NAME.matcher(request);
            String name = n.find() ? n.group(1) : "";
            Runnable hook = onMembers;
            if (hook != null) {
                hook.run();
            }
            body = "{\"playerId\":\"" + id + "\",\"displayName\":\"" + name + "\"}";
        } else {
            status = 404;
            body = "{}";
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
