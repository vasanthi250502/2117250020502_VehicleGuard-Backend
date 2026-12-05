package com.vehicleguard.server;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

import com.fazecast.jSerialComm.SerialPort;
import com.vehicleguard.model.VehicleEvent;
import com.vehicleguard.rmi.VehicleRemote;

public class SensorReceiver {

    private static final String PORT_NAME = "COM3";
    private static final int BAUD_RATE = 115200;

    public static void main(String[] args) {

        SerialPort port = SerialPort.getCommPort(PORT_NAME);

        try {
            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            VehicleRemote remote =
                    (VehicleRemote) registry.lookup("VehicleGuardService");

            port.setComPortParameters(
                    BAUD_RATE, 8, SerialPort.ONE_STOP_BIT,
                    SerialPort.NO_PARITY);

            port.setComPortTimeouts(
                    SerialPort.TIMEOUT_READ_SEMI_BLOCKING, 0, 0);

            if (!port.openPort()) {
                System.out.println("Cannot open COM3!");
                return;
            }

            System.out.println("VehicleGuard USB Receiver Started!");
            System.out.println("Connected to ESP32 on COM3.");

            float distance = 0;
            String vehicleStatus = "";
            String riskLevel = "";
            String ledStatus = "";

            boolean previousDanger = false;

            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(port.getInputStream()))) {

                String line;

                while ((line = reader.readLine()) != null) {

                    line = line.trim();

                    if (line.startsWith("Distance:")) {
                        String value = line.substring(9)
                                .replace("cm", "").trim();
                        distance = Float.parseFloat(value);
                    }

                    else if (line.startsWith("Status:")) {
                        vehicleStatus = line.substring(7).trim();
                    }

                    else if (line.startsWith("Risk:")) {
                        riskLevel = line.substring(5).trim();
                    }

                    else if (line.startsWith("LED:")) {
                        ledStatus = line.substring(4).trim();

                        if (!vehicleStatus.isEmpty()
                                && !riskLevel.isEmpty()) {

                            VehicleEvent event = new VehicleEvent(
                                    distance,
                                    vehicleStatus,
                                    riskLevel,
                                    "OFF",
                                    ledStatus
                            );

                            // Send every reading to dashboard
                            remote.updateLiveReading(event);

                            System.out.println(
                                    "Distance: " + distance
                                    + " | Status: " + vehicleStatus
                                    + " | Risk: " + riskLevel
                                    + " | LED: " + ledStatus);

                            boolean currentDanger =
                                    vehicleStatus.equalsIgnoreCase("DANGER");

                            // Save only when a new DANGER begins
                            if (currentDanger && !previousDanger) {
                                remote.receiveEvent(event);

                                System.out.println(
                                        "DANGER event sent to database: "
                                        + distance + " cm");
                            }

                            previousDanger = currentDanger;
                        }
                    }
                }
            }

        } catch (Exception e) {
            System.out.println("Receiver Error: " + e.getMessage());
            e.printStackTrace();

        } finally {
            if (port.isOpen()) {
                port.closePort();
            }
        }
    }
}