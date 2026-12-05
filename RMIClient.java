package com.vehicleguard.rmi;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

import com.vehicleguard.model.VehicleEvent;

public class RMIClient {

    public static void main(String[] args) {

        try {
            Registry registry =
                    LocateRegistry.getRegistry("localhost", 1099);

            VehicleRemote remote =
                    (VehicleRemote) registry.lookup("VehicleGuardService");

            VehicleEvent event =
                    new VehicleEvent(15, "WARNING", "MEDIUM", "OFF", "YELLOW");

            remote.receiveEvent(event);

            System.out.println("Vehicle Event Sent Successfully!");

        } catch (Exception e) {
            System.out.println("RMI Client Error!");
            e.printStackTrace();
        }
    }
}
