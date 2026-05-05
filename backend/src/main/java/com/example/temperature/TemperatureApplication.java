package com.example.temperature;

import com.example.temperature.service.OpenHardwareMonitorController;
import com.example.temperature.service.TemperatureService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class TemperatureApplication {
    public static void main(String[] args) throws IOException {
        int port = 8081;
        HttpServer httpServer = HttpServer.create(new InetSocketAddress(port), 0);
        httpServer.createContext("/api/current-temp", new CurrentTempHandler());
        httpServer.createContext("/api/enable-ohm", new EnableOhmHandler());
        httpServer.createContext("/", new StaticFileHandler());
        httpServer.setExecutor(null);
        System.out.println("Server started at http://localhost:" + port);
        httpServer.start();
    }

    private static class CurrentTempHandler implements HttpHandler {
        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"GET".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            try {
                double temp = new TemperatureService().getCurrentCpuTemperature();
                String body = "{\"cpu_temp\": " + String.format("%.1f", temp) + "}";
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                byte[] responseBytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, responseBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(responseBytes);
                }
            } catch (Exception ex) {
                String body = "{\"cpu_temp\": null, \"error\": \"" + ex.getMessage().replace("\"", "\\\"") + "\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                byte[] responseBytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(500, responseBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(responseBytes);
                }
            }
        }
    }

    private static class EnableOhmHandler implements HttpHandler {
        private static final int OHM_PORT = Integer.parseInt(System.getenv().getOrDefault("OPENHARDWAREMONITOR_PORT", "8085"));

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
                exchange.sendResponseHeaders(405, -1);
                return;
            }

            try {
                String body = new OpenHardwareMonitorController().enableRemoteWebServer(OHM_PORT);
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                byte[] responseBytes = ("{\"status\": \"ok\", \"message\": \"" + body.replace("\"", "\\\"") + "\"}").getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, responseBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(responseBytes);
                }
            } catch (Exception ex) {
                String body = "{\"status\": \"error\", \"message\": \"" + ex.getMessage().replace("\"", "\\\"") + "\"}";
                exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
                byte[] responseBytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(500, responseBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(responseBytes);
                }
            }
        }
    }

    private static class StaticFileHandler implements HttpHandler {
        private static final Map<String, String> MIME_TYPES = new HashMap<>();
        static {
            MIME_TYPES.put(".html", "text/html; charset=UTF-8");
            MIME_TYPES.put(".css", "text/css; charset=UTF-8");
            MIME_TYPES.put(".js", "application/javascript; charset=UTF-8");
        }

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            String path = exchange.getRequestURI().getPath();
            if (path == null || path.equals("/")) {
                path = "/index.html";
            }
            if (path.endsWith("/")) {
                path += "index.html";
            }
            String resourcePath = "/static" + path;
            try (InputStream inputStream = TemperatureApplication.class.getResourceAsStream(resourcePath)) {
                if (inputStream == null) {
                    exchange.sendResponseHeaders(404, -1);
                    return;
                }
                String extension = path.contains(".") ? path.substring(path.lastIndexOf('.')) : "";
                String contentType = MIME_TYPES.getOrDefault(extension, "application/octet-stream");
                exchange.getResponseHeaders().set("Content-Type", contentType);
                byte[] fileBytes = inputStream.readAllBytes();
                exchange.sendResponseHeaders(200, fileBytes.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(fileBytes);
                }
            }
        }
    }
}
