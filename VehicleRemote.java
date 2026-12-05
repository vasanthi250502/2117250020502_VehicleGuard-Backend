package com.vehicleguard.rmi;

import java.rmi.Remote;
import java.rmi.RemoteException;
import com.vehicleguard.model.VehicleEvent;

public interface VehicleRemote extends Remote {

    void receiveEvent(VehicleEvent event) throws RemoteException;

    void updateLiveReading(VehicleEvent event) throws RemoteException;

    VehicleEvent getLatestReading() throws RemoteException;
}