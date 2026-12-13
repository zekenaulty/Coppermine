package dev.mycraft.copperline;

import net.minecraft.world.phys.Vec3;

/** Shared flight switches and course calculation for the boat transmission and the wearable governor. */
public final class ClockworkFlight {
    private ClockworkFlight(){}
    public static Vec3 course(int keys,float yaw,float pitch,double travel,double lift) {
        int fore=((keys&ClockworkChopper.FORWARD)!=0?1:0)-((keys&ClockworkChopper.BACK)!=0?1:0);
        int side=((keys&ClockworkChopper.RIGHT)!=0?1:0)-((keys&ClockworkChopper.LEFT)!=0?1:0);
        int vertical=((keys&ClockworkChopper.RISE)!=0?1:0)-((keys&ClockworkChopper.DESCEND)!=0?1:0);
        var course=Vec3.directionFromRotation(pitch,yaw).scale(fore).add(Vec3.directionFromRotation(0,yaw+90).scale(side));
        if(course.lengthSqr()>1)course=course.normalize();
        return new Vec3(course.x*travel,(vertical==0?course.y:vertical)*lift,course.z*travel);
    }
}
