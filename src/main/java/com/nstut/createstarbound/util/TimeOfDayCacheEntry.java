package com.nstut.createstarbound.util;

public class TimeOfDayCacheEntry {
    public Object levelRef;
    public long dayTime = -1;
    public float partialTick = -1;
    public float cachedValue;

    public boolean isValid(Object level, long currentDayTime, float currentPartialTick) {
        return this.levelRef == level
            && this.dayTime == currentDayTime
            && Float.compare(this.partialTick, currentPartialTick) == 0;
    }

    public void update(Object level, long currentDayTime, float currentPartialTick, float value) {
        this.levelRef = level;
        this.dayTime = currentDayTime;
        this.partialTick = currentPartialTick;
        this.cachedValue = value;
    }
}
