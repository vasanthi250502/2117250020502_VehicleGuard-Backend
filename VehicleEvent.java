package com.vehicleguard.model;

import java.io.Serializable;
import java.time.LocalDateTime;

public class VehicleEvent implements Serializable {

    private static final long serialVersionUID = 1L;

    private int eventId;
    private float distance;
    private String vehicleStatus;
    private String riskLevel;
    private String buzzerStatus;
    private String ledStatus;
    private LocalDateTime eventTime;

    // Constructor for new sensor events
    public VehicleEvent(
            float distance,
            String vehicleStatus,
            String riskLevel,
            String buzzerStatus,
            String ledStatus) {

        this.eventId = 0;
        this.distance = distance;
        this.vehicleStatus = vehicleStatus;
        this.riskLevel = riskLevel;
        this.buzzerStatus = buzzerStatus;
        this.ledStatus = ledStatus;
        this.eventTime = LocalDateTime.now();
    }

    // Constructor for events retrieved from MySQL
    public VehicleEvent(
            int eventId,
            float distance,
            String vehicleStatus,
            String riskLevel,
            String buzzerStatus,
            String ledStatus,
            LocalDateTime eventTime) {

        this.eventId = eventId;
        this.distance = distance;
        this.vehicleStatus = vehicleStatus;
        this.riskLevel = riskLevel;
        this.buzzerStatus = buzzerStatus;
        this.ledStatus = ledStatus;
        this.eventTime = eventTime;
    }

    public int getEventId() {
        return eventId;
    }

    public float getDistance() {
        return distance;
    }

    public String getVehicleStatus() {
        return vehicleStatus;
    }

    public String getRiskLevel() {
        return riskLevel;
    }

    public String getBuzzerStatus() {
        return buzzerStatus;
    }

    public String getLedStatus() {
        return ledStatus;
    }

    public LocalDateTime getEventTime() {
        return eventTime;
    }
}