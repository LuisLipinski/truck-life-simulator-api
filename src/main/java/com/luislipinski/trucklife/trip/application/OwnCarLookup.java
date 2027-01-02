package com.luislipinski.trucklife.trip.application;

import java.util.UUID;

/** Tells whether a courier owns a car. The vehicle module knows the purchases, so it provides the implementation. */
public interface OwnCarLookup {
    boolean hasOwnCar(UUID careerId);
}
