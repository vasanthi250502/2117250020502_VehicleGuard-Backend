package com.vehicleguard.api;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import com.vehicleguard.database.VehicleEventDAO;
import com.vehicleguard.model.VehicleEvent;

public class VehicleGuardHttpServer {

    private static volatile VehicleEvent latestEvent = null;
    private static volatile boolean connected = false;

    private static final VehicleEventDAO dao = new VehicleEventDAO();

    public static void main(String[] args) throws Exception {

        String portValue = System.getenv("PORT");
        int port = (portValue == null) ? 8080 : Integer.parseInt(portValue);

        HttpServer server = HttpServer.create(
                new InetSocketAddress("0.0.0.0", port), 0);

        server.createContext("/api/live", VehicleGuardHttpServer::sendLiveData);
        server.createContext("/api/events", VehicleGuardHttpServer::sendEvents);
        server.createContext("/api/events/export.csv", VehicleGuardHttpServer::exportCSV);
        server.createContext("/api/esp32/data", VehicleGuardHttpServer::receiveESP32Data);
        server.createContext("/api/esp32/connect", VehicleGuardHttpServer::connectESP32);
        server.createContext("/api/esp32/disconnect", VehicleGuardHttpServer::disconnectESP32);

        server.setExecutor(null);
        server.start();

        System.out.println("VehicleGuard HTTP Server started on port " + port);
    }

    private static void addHeaders(HttpExchange exchange) {

        exchange.getResponseHeaders().set("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        exchange.getResponseHeaders().set("Access-Control-Allow-Headers", "Content-Type");
    }

    private static void sendResponse(HttpExchange exchange, int status, String response)
            throws IOException {

        addHeaders(exchange);

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            exchange.close();
            return;
        }

        byte[] data = response.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(status, data.length);

        try (OutputStream output = exchange.getResponseBody()) {
            output.write(data);
        }
    }

    private static void sendLiveData(HttpExchange exchange) throws IOException {

        if (latestEvent == null) {
            sendResponse(exchange, 200,
                    "{\"success\":true,\"status\":\"WAITING\",\"message\":\"Waiting for ESP32 data\"}");
            return;
        }

        VehicleEvent event = latestEvent;

        String json = "{"
                + "\"success\":true,"
                + "\"distance\":" + event.getDistance() + ","
                + "\"vehicleStatus\":\"" + escape(event.getVehicleStatus()) + "\","
                + "\"riskLevel\":\"" + escape(event.getRiskLevel()) + "\","
                + "\"buzzerStatus\":\"" + escape(event.getBuzzerStatus()) + "\","
                + "\"ledStatus\":\"" + escape(event.getLedStatus()) + "\""
                + "}";

        sendResponse(exchange, 200, json);
    }

    private static void sendEvents(HttpExchange exchange) throws IOException {

        try {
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
                    .append("\"vehicleStatus\":\"").append(escape(event.getVehicleStatus())).append("\",")
                    .append("\"riskLevel\":\"").append(escape(event.getRiskLevel())).append("\",")
                    .append("\"buzzerStatus\":\"").append(escape(event.getBuzzerStatus())).append("\",")
                    .append("\"ledStatus\":\"").append(escape(event.getLedStatus())).append("\",")
                    .append("\"eventTime\":\"").append(escape(String.valueOf(event.getEventTime()))).append("\"")
                    .append("}");
            }

            json.append("]");
            sendResponse(exchange, 200, json.toString());

        } catch (Exception e) {
            sendResponse(exchange, 500,
                    "{\"success\":false,\"message\":\"Unable to fetch events\"}");
        }
    }

    private static void receiveESP32Data(HttpExchange exchange) throws IOException {

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            sendResponse(exchange, 405,
                    "{\"success\":false,\"message\":\"Use POST method\"}");
            return;
        }

        try {
            String body = new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);

            float distance = Float.parseFloat(getValue(body, "distance"));
            String status = getValue(body, "vehicleStatus");
            String risk = getValue(body, "riskLevel");
            String led = getValue(body, "ledStatus");
            String buzzer = getValue(body, "buzzerStatus");

            if (status == null) status = "UNKNOWN";
            if (risk == null) risk = "LOW";
            if (led == null) led = "OFF";
            if (buzzer == null) buzzer = "OFF";

            VehicleEvent event = new VehicleEvent(
                    distance, status, risk, buzzer, led);

            latestEvent = event;
            connected = true;

            boolean saved = dao.saveEvent(event);

            sendResponse(exchange, 200,
                    "{\"success\":true,\"saved\":" + saved
                    + ",\"message\":\"ESP32 data received successfully\"}");

        } catch (Exception e) {
            sendResponse(exchange, 400,
                    "{\"success\":false,\"message\":\"Invalid ESP32 data\"}");
        }
    }

    private static String getValue(String json, String key) {

        Pattern pattern = Pattern.compile(
                "\"" + Pattern.quote(key) + "\"\\s*:\\s*(?:\"([^\"]*)\"|([-+]?\\d+(?:\\.\\d+)?))");

        Matcher matcher = pattern.matcher(json);

        if (matcher.find()) {
            return matcher.group(1) != null
                    ? matcher.group(1)
                    : matcher.group(2);
        }

        return null;
    }

    private static void connectESP32(HttpExchange exchange) throws IOException {

        connected = true;

        sendResponse(exchange, 200,
                "{\"success\":true,\"connected\":true}");
    }

    private static void disconnectESP32(HttpExchange exchange) throws IOException {

        connected = false;

        sendResponse(exchange, 200,
                "{\"success\":true,\"connected\":false}");
    }

    private static void exportCSV(HttpExchange exchange) throws IOException {

        try {
            List<VehicleEvent> events = dao.getAllEvents();

            StringBuilder csv = new StringBuilder();

            csv.append("Event ID,Distance,Vehicle Status,Risk Level,Buzzer,LED,Event Time\n");

            for (VehicleEvent event : events) {

                csv.append(event.getEventId()).append(",")
                   .append(event.getDistance()).append(",")
                   .append(event.getVehicleStatus()).append(",")
                   .append(event.getRiskLevel()).append(",")
                   .append(event.getBuzzerStatus()).append(",")
                   .append(event.getLedStatus()).append(",")
                   .append(event.getEventTime()).append("\n");
            }

            addHeaders(exchange);

            byte[] data = csv.toString().getBytes(StandardCharsets.UTF_8);

            exchange.getResponseHeaders().set(
                    "Content-Type", "text/csv; charset=UTF-8");

            exchange.getResponseHeaders().set(
                    "Content-Disposition", "attachment; filename=vehicle_events.csv");

            exchange.sendResponseHeaders(200, data.length);

            try (OutputStream output = exchange.getResponseBody()) {
                output.write(data);
            }

        } catch (Exception e) {
            sendResponse(exchange, 500,
                    "{\"success\":false,\"message\":\"CSV export failed\"}");
        }
    }

    private static String escape(String value) {

        if (value == null) {
            return "";
        }

        return value.replace("\\", "\\\\")
                    .replace("\"", "\\\"");
    }
}
