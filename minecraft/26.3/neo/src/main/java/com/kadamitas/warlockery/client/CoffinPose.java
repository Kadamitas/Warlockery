package com.kadamitas.warlockery.client;

/** The body and equipment layers share this flag for a single extracted avatar pose. */
public interface CoffinPose {
    boolean warlockery$inCoffin();
    void warlockery$setInCoffin(boolean inCoffin);
}
