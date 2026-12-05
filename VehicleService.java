package com.vehicleguard.service;

import com.vehicleguard.model.VehicleEvent;
import com.vehicleguard.database.VehicleEventDAO;
import com.vehicleguard.datastructure.EventQueue;

public class VehicleService {

    private final EventQueue queue = new EventQueue();
    private final VehicleEventDAO dao = new VehicleEventDAO();

    public synchronized void processEvent(VehicleEvent event) {

        if (event == null) {
            System.out.println("Invalid vehicle event!");
            return;
        }

        String status = event.getVehicleStatus();

        // Only DANGER events are processed.
        if (status == null ||
            !status.equalsIgnoreCase("DANGER")) {

            System.out.println("SAFE/Invalid event ignored.");
            return;
        }

        queue.addEvent(event);

        while (!queue.isEmpty()) {

            VehicleEvent current = queue.getEvent();

            dao.saveEvent(current);

            System.out.println(
                "DANGER event processed: " +
                current.getDistance() + " cm"
            );
        }
    }
}