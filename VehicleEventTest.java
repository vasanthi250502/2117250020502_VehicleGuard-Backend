package com.vehicleguard.database;

import com.vehicleguard.model.VehicleEvent;

public class VehicleEventTest {

    public static void main(String[] args) {

        VehicleEvent event = new VehicleEvent(
            8, "DANGER", "HIGH", "ON", "RED"
        );

        VehicleEventDAO dao = new VehicleEventDAO();

        dao.saveEvent(event);
    }
}