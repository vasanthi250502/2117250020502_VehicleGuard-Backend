package com.vehicleguard.rmi;

import java.rmi.registry.LocateRegistry;
import java.rmi.registry.Registry;

public class RMIServer {

    public static void main(String[] args) {

        try {
            Registry registry;

            try {
                registry = LocateRegistry.createRegistry(1099);
            } catch (Exception e) {
                registry = LocateRegistry.getRegistry(1099);
            }

            VehicleRemoteImpl service = new VehicleRemoteImpl();

            registry.rebind("VehicleGuardService", service);

            System.out.println("VehicleGuard RMI Server Started!");
            System.out.println("Waiting for vehicle events...");

        } catch (Exception e) {
            System.out.println("RMI Server Error: " + e.getMessage());
            e.printStackTrace();
        }
    }
}