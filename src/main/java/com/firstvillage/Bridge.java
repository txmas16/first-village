package com.firstvillage;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Server thread and client share one JVM in singleplayer. */
public class Bridge {
    public static final int NORMAL_SPAWN = -2;
    public static volatile List<VillagePicker.Option> options;
    public static volatile CompletableFuture<Integer> choice;
}
