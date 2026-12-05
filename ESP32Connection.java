package com.vehicleguard.server;

import com.fazecast.jSerialComm.SerialPort;
import com.vehicleguard.model.VehicleEvent;
import com.vehicleguard.rmi.VehicleRemote;

import java.io.BufferedReader;
import java.io.InputStreamReader;

public class ESP32Connection {

    private SerialPort serialPort;
    private BufferedReader reader;
    private VehicleRemote remote;
    private volatile boolean running = false;

    public ESP32Connection(VehicleRemote remote) {
        this.remote = remote;
    }

    public boolean connect(String portName) {

        try {
            serialPort = SerialPort.getCommPort(portName);
            serialPort.setBaudRate(115200);
            serialPort.setNumDataBits(8);
            serialPort.setNumStopBits(SerialPort.ONE_STOP_BIT);
            serialPort.setParity(SerialPort.NO_PARITY);
            serialPort.setComPortTimeouts(
                    SerialPort.TIMEOUT_READ_BLOCKING, 1000, 0);

            if (!serialPort.openPort()) {
                System.err.println("ESP32 connection failed!");
                return false;
            }

            reader = new BufferedReader(
                    new InputStreamReader(serialPort.getInputStream()));

            running = true;

            Thread readerThread = new Thread(
                    this::readSensorData,
                    "ESP32-Serial-Reader");

            readerThread.setDaemon(true);
            readerThread.start();

            System.out.println("ESP32 connected on " + portName);
            return true;

        } catch (Exception e) {
            System.err.println("ESP32 connection error: " + e.getMessage());
            disconnect();
            return false;
        }
    }

    private void readSensorData() {

        boolean previousDanger = false;

        while (running) {

            try {
                String line = reader.readLine();

                if (line == null || line.trim().isEmpty()) {
                    continue;
                }

                String[] values = line.trim().split(",");

                if (values.length < 4) {
                    continue;
                }

                float distance = Float.parseFloat(values[0].trim());

                String vehicleStatus = values[1].trim();
                String riskLevel = values[2].trim();
                String ledStatus = values[3].trim();

                VehicleEvent event = new VehicleEvent(
                        distance,
                        vehicleStatus,
                        riskLevel,
                        "OFF",
                        ledStatus
                );

                // Update live dashboard for every sensor reading.
                remote.updateLiveReading(event);

                boolean currentDanger =
                        "DANGER".equalsIgnoreCase(vehicleStatus);

                // Save only when a new DANGER event begins.
                if (currentDanger && !previousDanger) {
                    remote.receiveEvent(event);
                }

                previousDanger = currentDanger;

            } catch (NumberFormatException e) {
                System.err.println("Invalid ESP32 sensor data: " + e.getMessage());

            } catch (Exception e) {
                if (running) {
                    System.err.println("ESP32 reading error: " + e.getMessage());
                }
                break;
            }
        }

        running = false;
        closePort();
    }

    public void disconnect() {

        running = false;
        closePort();

        System.out.println("ESP32 disconnected.");
    }

    private synchronized void closePort() {

        try {
            if (reader != null) {
                reader.close();
                reader = null;
            }
        } catch (Exception e) {
            System.err.println("Reader close error: " + e.getMessage());
        }

        if (serialPort != null && serialPort.isOpen()) {
            serialPort.closePort();
        }
    }

    public boolean isConnected() {
        return running && serialPort != null && serialPort.isOpen();
    }
}