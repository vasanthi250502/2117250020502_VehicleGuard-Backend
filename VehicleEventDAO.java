package com.vehicleguard.database;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.vehicleguard.model.VehicleEvent;

public class VehicleEventDAO {

    private static final String INSERT_SQL =
            "INSERT INTO vehicle_events "
          + "(distance_cm, vehicle_status, risk_level, led_status) "
          + "VALUES (?, ?, ?, ?)";

    private static final String SELECT_SQL =
            "SELECT event_id, distance_cm, vehicle_status, "
          + "risk_level, led_status, event_time "
          + "FROM vehicle_events "
          + "WHERE vehicle_status = 'DANGER' "
          + "ORDER BY event_id DESC";

    public boolean saveEvent(VehicleEvent event) {

        if (event == null ||
                !"DANGER".equalsIgnoreCase(event.getVehicleStatus())) {
            return false;
        }

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(INSERT_SQL)) {

            ps.setFloat(1, event.getDistance());
            ps.setString(2, "DANGER");
            ps.setString(3, "HIGH");
            ps.setString(4, "RED");

            int result = ps.executeUpdate();

            if (result > 0) {
                System.out.println("DANGER EVENT SAVED SUCCESSFULLY!");
                return true;
            }

        } catch (SQLException e) {
            System.err.println("MYSQL INSERT FAILED: " + e.getMessage());
            e.printStackTrace();
        }

        return false;
    }

    public List<VehicleEvent> getAllEvents() {

        List<VehicleEvent> events = new ArrayList<>();

        try (Connection con = DBConnection.getConnection();
             PreparedStatement ps = con.prepareStatement(SELECT_SQL);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {

                Timestamp timestamp = rs.getTimestamp("event_time");

                VehicleEvent event = new VehicleEvent(
                        rs.getInt("event_id"),
                        rs.getFloat("distance_cm"),
                        rs.getString("vehicle_status"),
                        rs.getString("risk_level"),
                        "OFF",
                        rs.getString("led_status"),
                        timestamp != null
                                ? timestamp.toLocalDateTime()
                                : null
                );

                events.add(event);
            }

        } catch (SQLException e) {
            System.err.println("HISTORY RETRIEVAL FAILED: " + e.getMessage());
            e.printStackTrace();
        }

        return events;
    }

    public boolean exportToCSV(Path filePath) {

        List<VehicleEvent> events = getAllEvents();

        try {
            Path parent = filePath.getParent();

            if (parent != null) {
                Files.createDirectories(parent);
            }

            StringBuilder csv = new StringBuilder();

            csv.append("Event ID,Distance (cm),Vehicle Status,")
               .append("Risk Level,LED Status,Event Time\n");

            for (VehicleEvent event : events) {

                csv.append(event.getEventId()).append(",");
                csv.append(event.getDistance()).append(",");
                csv.append("DANGER,HIGH,RED,");

                csv.append(csvValue(
                        event.getEventTime() == null
                                ? ""
                                : event.getEventTime().toString()
                ));

                csv.append("\n");
            }

            Files.write(
                    filePath,
                    ("\uFEFF" + csv).getBytes(StandardCharsets.UTF_8)
            );

            System.out.println("CSV EXPORTED: " + filePath);
            return true;

        } catch (Exception e) {
            System.err.println("CSV EXPORT FAILED: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    private String csvValue(String value) {

        if (value == null) {
            return "";
        }

        return "\"" + value.replace("\"", "\"\"") + "\"";
    }
}