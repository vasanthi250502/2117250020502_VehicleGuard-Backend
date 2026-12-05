package com.vehicleguard.datastructure;

import java.util.LinkedList;
import java.util.Queue;

import com.vehicleguard.model.VehicleEvent;

public class EventQueue {

    private Queue<VehicleEvent> events = new LinkedList<>();

    public void addEvent(VehicleEvent event) {
        events.add(event);
        System.out.println("Event Added to Queue");
    }

    public VehicleEvent getEvent() {
        return events.poll();
    }

    public boolean isEmpty() {
        return events.isEmpty();
    }

    public int getSize() {
        return events.size();
    }
}
