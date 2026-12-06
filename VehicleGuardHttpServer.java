package com.vehicleguard.api;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import com.vehicleguard.database.VehicleEventDAO;
import com.vehicleguard.model.VehicleEvent;

public class VehicleGuardHttpServer {

    private static final VehicleEventDAO dao = new VehicleEventDAO();

    private static volatile VehicleEvent latestEvent;
    private static volatile boolean connected = false;

    public static void main(String[] args) {

        try {
            String portValue = System.getenv("PORT");
            int port = (portValue == null) ? 8080 :
                       Integer.parseInt(portValue);

            HttpServer server = HttpServer.create(
                    new InetSocketAddress("0.0.0.0", port), 0);

            server.createContext("/api/",
                    VehicleGuardHttpServer::handleRequest);

            server.setExecutor(Executors.newCachedThreadPool());
            server.start();

            System.out.println("VehicleGuard backend started!");
            System.out.println("Port: " + port);

        } catch (Exception e) {
            System.err.println("SERVER START FAILED");
            e.printStackTrace();
        }
    }

    private static void handleRequest(HttpExchange exchange)
            throws IOException {

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Origin", "*");

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Methods", "GET, POST, OPTIONS");

        exchange.getResponseHeaders().set(
                "Access-Control-Allow-Headers", "Content-Type");

        String path = exchange.getRequestURI().getPath();
        String method = exchange.getRequestMethod();

        if (method.equalsIgnoreCase("OPTIONS")) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        try {
            if (path.equals("/api/live") && method.equals("GET")) {
                sendLiveData(exchange);
            }
            else if (path.equals("/api/events") && method.equals("GET")) {
                sendEvents(exchange);
            }
            else if (path.equals("/api/esp32/data")
                    && method.equals("POST")) {
                receiveESP32Data(exchange);
            }
            else if (path.equals("/api/esp32/connect")
                    && method.equals("POST")) {
                connected = true;
                sendJson(exchange, 200,
                        "{\"connected\":true}");
            }
            else if (path.equals("/api/esp32/disconnect")
                    && method.equals("POST")) {
                connected = false;
                sendJson(exchange, 200,
                        "{\"connected\":false}");
            }
            else if (path.equals("/api/events/export.csv")
                    && method.equals("GET")) {
                exportCSV(exchange);
            }
            else {
                sendJson(exchange, 404,
                        "{\"message\":\"Endpoint not found\"}");
            }

        } catch (Exception e) {
            e.printStackTrace();
            sendJson(exchange, 500,
                    "{\"message\":\"Server error\"}");
        }
    }

    private static void receiveESP32Data(HttpExchange exchange)
            throws IOException {

        String body = new String(
                exchange.getRequestBody().readAllBytes(),
                StandardCharsets.UTF_8);

        String distanceValue = extractNumber(body, "distance");
        String status = extractString(body, "vehicleStatus");
        String risk = extractString(body, "riskLevel");
        String led = extractString(body, "ledStatus");
        String buzzer = extractString(body, "buzzerStatus");

        if (distanceValue == null ||
                status == null || risk == null || led == null) {

            sendJson(exchange, 400,
                    "{\"message\":\"Invalid sensor data\"}");
            return;
        }

        float distance = Float.parseFloat(distanceValue);

        if (buzzer == null) {
            buzzer = "OFF";
        }

        VehicleEvent event = new VehicleEvent(
                distance, status, risk, buzzer, led);

        latestEvent = event;
        connected = true;

        boolean saved = dao.saveEvent(event);

        sendJson(exchange, 200,
                "{\"success\":true,\"saved\":" + saved + "}");
    }

    private static void sendLiveData(HttpExchange exchange)
            throws IOException {

        VehicleEvent event = latestEvent;

        if (event == null) {
            sendJson(exchange, 200,
                    "{\"distance\":0,"
                    + "\"vehicleStatus\":\"WAITING\","
                    + "\"riskLevel\":\"WAITING\","
                    + "\"ledStatus\":\"OFF\","
                    + "\"connected\":false}");
            return;
        }

        String json = "{"
                + "\"distance\":" + event.getDistance() + ","
                + "\"vehicleStatus\":\""
                + escape(event.getVehicleStatus()) + "\","
                + "\"riskLevel\":\""
                + escape(event.getRiskLevel()) + "\","
                + "\"ledStatus\":\""
                + escape(event.getLedStatus()) + "\","
                + "\"connected\":" + connected
                + "}";

        sendJson(exchange, 200, json);
    }

    private static void sendEvents(HttpExchange exchange)
            throws IOException {

        List<VehicleEvent> events = dao.getAllEvents();

        StringBuilder json = new StringBuilder("[");
        boolean first = true;

        for (VehicleEvent event : events) {

            if (!first) {
                json.append(",");
            }

            first = false;

            json.append("{")
                .append("\"eventId\":").append(event.getEventId()).append(",")
                .append("\"distance\":").append(event.getDistance()).append(",")
                .append("\"vehicleStatus\":\"")
                .append(escape(event.getVehicleStatus())).append("\",")
                .append("\"riskLevel\":\"")
                .append(escape(event.getRiskLevel())).append("\",")
                .append("\"ledStatus\":\"")
                .append(escape(event.getLedStatus())).append("\",")
                .append("\"eventTime\":\"")
                .append(event.getEventTime() == null
                        ? "" : escape(event.getEventTime().toString()))
                .append("\"}");
        }

        json.append("]");
        sendJson(exchange, 200, json.toString());
    }

    private static void exportCSV(HttpExchange exchange)
            throws IOException {

        List<VehicleEvent> events = dao.getAllEvents();

        StringBuilder csv = new StringBuilder();

        csv.append("Event ID,Distance (cm),Vehicle Status,")
           .append("Risk Level,LED Status,Event Time\n");

        for (VehicleEvent event : events) {

            csv.append(event.getEventId()).append(",")
               .append(event.getDistance()).append(",")
               .append(event.getVehicleStatus()).append(",")
               .append(event.getRiskLevel()).append(",")
               .append(event.getLedStatus()).append(",")
               .append(event.getEventTime() == null
                       ? "" : event.getEventTime().toString())
               .append("\n");
        }

        byte[] data = csv.toString().getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", "text/csv; charset=UTF-8");

        exchange.getResponseHeaders().set(
                "Content-Disposition",
                "attachment; filename=\"VehicleGuard_History.csv\"");

        exchange.sendResponseHeaders(200, data.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(data);
        }
    }

    private static String extractString(String json, String key) {

        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(key)
                + "\"\\s*:\\s*\"([^\"]*)\"");

        Matcher matcher = pattern.matcher(json);

        return matcher.find() ? matcher.group(1) : null;
    }

    private static String extractNumber(String json, String key) {

        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(key)
                + "\"\\s*:\\s*(-?\\d+(?:\\.\\d+)?)");

        Matcher matcher = pattern.matcher(json);

        return matcher.find() ? matcher.group(1) : null;
    }

    private static void sendJson(
            HttpExchange exchange, int status, String json)
            throws IOException {

        byte[] data = json.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set(
                "Content-Type", "application/json; charset=UTF-8");

        exchange.sendResponseHeaders(status, data.length);

        try (OutputStream os = exchange.getResponseBody()) {
            os.write(data);
        }
    }

    private static String escape(String value) {

        if (value == null) {
            return "";
        }

        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"")
                    .replace("\n", "\\n")
                    .replace("\r", "\\r");
    }
}