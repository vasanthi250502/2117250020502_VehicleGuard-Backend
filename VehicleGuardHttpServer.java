package com.vehicleguard.api;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;
import java.util.List;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import com.vehicleguard.database.VehicleEventDAO;
import com.vehicleguard.model.VehicleEvent;
import com.vehicleguard.rmi.VehicleRemote;
import com.vehicleguard.server.ESP32Connection;

public class VehicleGuardHttpServer {

    private static VehicleRemote remote;
    private static ESP32Connection esp32;

    private static final VehicleEventDAO dao = new VehicleEventDAO();

    private static boolean connected = false;

    public static void main(String[] args) {

        try {
            // Connect to the existing RMI server
            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            remote = (VehicleRemote)
                    registry.lookup("VehicleGuardService");

            System.out.println("RMI connection successful!");

            // Start HTTP server
            HttpServer server =
                    HttpServer.create(new InetSocketAddress(8080), 0);

            server.createContext("/api/", VehicleGuardHttpServer::handleRequest);

            server.setExecutor(Executors.newCachedThreadPool());
            server.start();

            System.out.println("VehicleGuard website backend started!");
            System.out.println("Open your browser at http://localhost:8080");

        } catch (Exception e) {
            System.err.println("SERVER START FAILED: " + e.getMessage());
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

            else if (path.equals("/api/esp32/connect")
                    && method.equals("POST")) {
                connectESP32(exchange);
            }

            else if (path.equals("/api/esp32/disconnect")
                    && method.equals("POST")) {
                disconnectESP32(exchange);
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

    private static void sendLiveData(HttpExchange exchange)
            throws Exception {

        VehicleEvent event = remote.getLatestReading();

        if (event == null) {
            sendJson(exchange, 200,
                    "{\"distance\":0,"
                    + "\"vehicleStatus\":\"WAITING\","
                    + "\"riskLevel\":\"WAITING\","
                    + "\"ledStatus\":\"OFF\","
                    + "\"connected\":" + connected + "}");
            return;
        }

        String json = "{"
                + "\"distance\":" + event.getDistance() + ","
                + "\"vehicleStatus\":\"" + escape(event.getVehicleStatus()) + "\","
                + "\"riskLevel\":\"" + escape(event.getRiskLevel()) + "\","
                + "\"ledStatus\":\"" + escape(event.getLedStatus()) + "\","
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
                        ? ""
                        : escape(event.getEventTime().toString()))
                .append("\"}");
        }

        json.append("]");

        sendJson(exchange, 200, json.toString());
    }

    private static void connectESP32(HttpExchange exchange)
            throws IOException {

        try {
            if (!connected) {
                esp32 = new ESP32Connection(remote);
                esp32.connect("COM3");
                connected = true;
            }

            sendJson(exchange, 200,
                    "{\"connected\":true,"
                    + "\"message\":\"ESP32 connection requested\"}");

        } catch (Exception e) {
            connected = false;

            sendJson(exchange, 500,
                    "{\"connected\":false,"
                    + "\"message\":\"ESP32 connection failed\"}");
        }
    }

    private static void disconnectESP32(HttpExchange exchange)
            throws IOException {

        try {
            if (esp32 != null) {
                esp32.disconnect();
                esp32 = null;
            }

            connected = false;

            sendJson(exchange, 200,
                    "{\"connected\":false,"
                    + "\"message\":\"ESP32 disconnected\"}");

        } catch (Exception e) {
            sendJson(exchange, 500,
                    "{\"connected\":false,"
                    + "\"message\":\"Disconnect failed\"}");
        }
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
               .append("DANGER,HIGH,RED,")
               .append(event.getEventTime() == null
                       ? ""
                       : escape(event.getEventTime().toString()))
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