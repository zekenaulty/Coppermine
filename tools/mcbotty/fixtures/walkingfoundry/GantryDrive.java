package qa.walkingfoundry;

import com.simibubi.create.content.kinetics.gantry.GantryShaftBlock;
import com.simibubi.create.content.kinetics.gantry.GantryShaftBlockEntity;
import com.simibubi.create.content.kinetics.motor.CreativeMotorBlockEntity;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

import static qa.walkingfoundry.WalkingPilot.require;

/** Disposable tow rig. One block of live pinion travel pays for one press action or deck step.
 * Only whole, completed actions survive a stop. Never catch up from elapsed world time. */
final class GantryDrive {
    private float travel;
    private String hold = "stopped";

    boolean running() { return hold == null; }
    String report() { return running() ? "driving" : "held: " + hold; }

    void stop(String reason) {
        travel = 0;
        hold = reason;
    }

    void arm(ServerPlayer pilot, WalkingPilot.Crossing crossing) {
        require(!running(), "already driving");
        crossing.press.inspect(pilot, crossing);
        speed(pilot, crossing);
        hold = null;
    }

    void tick(ServerPlayer pilot, WalkingPilot.Crossing crossing) {
        try {
            travel += speed(pilot, crossing);
            if (travel < 1) return;
            crossing.press.advance(pilot, crossing);
            travel -= 1;
            if (crossing.pose == WalkingPilot.SPAN) stop("delivery complete");
            pilot.displayClientMessage(Component.literal(crossing.report()), true);
        } catch (IllegalStateException blocked) {
            stop(blocked.getMessage());
            if (pilot != null) pilot.sendSystemMessage(Component.literal(crossing.report()));
        }
    }

    private static float speed(ServerPlayer pilot, WalkingPilot.Crossing crossing) {
        require(pilot != null && pilot.getUUID().equals(crossing.owner), "pilot absent");
        var level = pilot.serverLevel();
        var first = crossing.start.north(2);
        var source = first.west();
        require(PilotAccess.permits(pilot, source), "drive inaccessible");
        Deck.read(level, source);
        if (!(level.getBlockEntity(source) instanceof CreativeMotorBlockEntity motor))
            throw new IllegalStateException("motor absent");
        float rpm = motor.getGeneratedSpeed();
        require(Float.isFinite(rpm) && rpm < 0 && rpm == motor.getSpeed() && motor.hasNetwork(), "motor stopped or reversed");
        // Inspect every link up to the moving pickup and its next cell. A stale speed at
        // one end of a severed or unloaded rail is insufficient authority to move.
        float step = 0;
        for (int i = 0; i <= crossing.pose + 1; i++) {
            var pos = first.east(i);
            var state = Deck.read(level, pos);
            require(PilotAccess.permits(pilot, pos) && state.getBlock() instanceof GantryShaftBlock
                    && state.getValue(GantryShaftBlock.FACING) == Direction.EAST
                    && !state.getValue(GantryShaftBlock.POWERED), "rail unavailable");
            if (!(level.getBlockEntity(pos) instanceof GantryShaftBlockEntity shaft))
                throw new IllegalStateException("missing shaft");
            require(motor.network.equals(shaft.network) && pos.west().equals(shaft.source)
                    && shaft.getSpeed() == rpm && !shaft.isOverStressed(), "rail disconnected");
            if (i == crossing.pose) step = shaft.getPinionMovementSpeed();
        }
        require(Float.isFinite(step) && step > 0 && step < 1, "invalid pinion travel");
        return step;
    }
}
