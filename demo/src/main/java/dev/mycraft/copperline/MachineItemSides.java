package dev.mycraft.copperline;

import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import java.util.EnumMap;
import java.util.Locale;
import java.util.function.Function;

/** A machine's six physical faces. Horizontal settings turn with its front. */
public final class MachineItemSides {
    public enum Face {
        FRONT, RIGHT, BACK, LEFT, TOP, BOTTOM;
        public Direction toWorld(Direction front){
            return switch(this){case FRONT->front;case RIGHT->front.getClockWise();case BACK->front.getOpposite();
                case LEFT->front.getCounterClockWise();case TOP->Direction.UP;case BOTTOM->Direction.DOWN;};
        }
        public static Face fromWorld(Direction front,Direction side){
            if(side==Direction.UP)return TOP;if(side==Direction.DOWN)return BOTTOM;
            if(side==front)return FRONT;if(side==front.getOpposite())return BACK;
            return side==front.getClockWise()?RIGHT:LEFT;
        }
        public String key(){return name().toLowerCase(Locale.ROOT);}
    }
    public enum Mode {
        DISABLED, INTAKE, FUEL, OUTPUT;
        public String key(){return name().toLowerCase(Locale.ROOT);}
    }
    private final EnumMap<Face,Mode> roles=new EnumMap<>(Face.class);
    private final Function<Face,Mode> defaults;
    public MachineItemSides(Function<Face,Mode> defaults){this.defaults=defaults;reset();}
    public Mode get(Face face){return roles.get(face);}
    public boolean set(Face face,Mode mode){return roles.put(face,mode)!=mode;}
    public boolean reset(){boolean changed=false;for(var f:Face.values())changed|=set(f,defaults.apply(f));return changed;}
    public CompoundTag save(){var tag=new CompoundTag();roles.forEach((face,mode)->tag.putString(face.key(),mode.key()));return tag;}
    public void load(CompoundTag tag){
        reset();
        for(var face:Face.values())if(tag.contains(face.key(),Tag.TAG_STRING))
            for(var mode:Mode.values())if(tag.getString(face.key()).equals(mode.key())){set(face,mode);break;}
    }
}
