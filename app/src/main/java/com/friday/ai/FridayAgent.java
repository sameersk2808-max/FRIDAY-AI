package com.friday.ai;

import android.content.Context;
import java.util.Locale;
import java.util.function.Consumer;

/** Shared command entry point backed by the Phase 4 validated agent planner. */
public final class FridayAgent {
    private FridayAgent() {}

    public static boolean handle(Context context, String command, Consumer<String> reply) {
        if (command == null || command.trim().isEmpty()) return false;
        String q = command.trim().toLowerCase(Locale.ROOT);

        if (FridaySelfDevelopment.handle(context, command, reply)) return true;
        if (FridayAgentBrain.handleControl(command, reply)) return true;
        if (FridayCommands.handle(context, command, reply)) return true;

        if (q.startsWith("agent ")) {
            FridayAgentBrain.plan(context, command.substring(6).trim(), reply);
            return true;
        }

        if (q.matches("scroll up|scroll down|back|go back|home|go home|open notifications|show notifications|open quick settings|show quick settings|open recent apps|show recent apps")) {
            FridayAccess service = FridayAccess.active;
            if (service == null) reply.accept("Enable FRIDAY accessibility first.");
            else if (!service.control(q)) reply.accept("Could not perform " + q);
            else reply.accept("System action requested: " + q);
            return true;
        }

        if (FridayAccess.executeRankedSearch(context, command, reply)) return true;
        return FridaySelfDevelopment.captureGap(context, command, reply);
    }
}
