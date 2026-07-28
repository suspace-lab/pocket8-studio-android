package com.pixtridge.studio;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

final class ConsoleTargets {
    private final Map<String, ConsoleTarget> targets;

    ConsoleTargets(String defaultPico8Cart) {
        Map<String, ConsoleTarget> registered = new LinkedHashMap<>();
        register(registered, new Tic80Target());
        register(registered, new Pico8CompatibleTarget(defaultPico8Cart));
        targets = Collections.unmodifiableMap(registered);
    }

    private static void register(Map<String, ConsoleTarget> targets, ConsoleTarget target) {
        if (targets.put(target.id(), target) != null) {
            throw new IllegalStateException("Duplicate console target " + target.id());
        }
    }

    ConsoleTarget require(String id) {
        ConsoleTarget target = targets.get(id);
        if (target == null) throw new IllegalArgumentException("Unsupported project target: " + id);
        return target;
    }

    List<ConsoleTarget> all() {
        return Collections.unmodifiableList(Arrays.asList(targets.values().toArray(new ConsoleTarget[0])));
    }
}
