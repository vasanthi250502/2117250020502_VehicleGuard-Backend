package com.vehicleguard.rmi;

import java.rmi.RemoteException;
import java.rmi.server.UnicastRemoteObject;

import com.vehicleguard.model.VehicleEvent;
import com.vehicleguard.service.VehicleService;

public class VehicleRemoteImpl extends UnicastRemoteObject
        implements VehicleRemote {

    private static final long serialVersionUID = 1L;

    private VehicleEvent latestReading;

    private final VehicleService vehicleService;

    public VehicleRemoteImpl() throws RemoteException {
        super();
        vehicleService = new VehicleService();
    }

    @Override
    public synchronized void receiveEvent(VehicleEvent event)
            throws RemoteException {

        if (event != null) {
            vehicleService.processEvent(event);
        }
    }

    @Override
    public synchronized void updateLiveReading(VehicleEvent event)
            throws RemoteException {

        latestReading = event;
    }

    @Override
    public synchronized VehicleEvent getLatestReading()
            throws RemoteException {

        return latestReading;
    }
}