package dev.zythis.coppermine;

import static dev.zythis.coppermine.FoldRoomRegistry.*;

import java.util.UUID;
import net.minecraft.core.GlobalPos;

/**
 * Evidence for a single installation. An item stamp can be copied. Neither a stamp on a block
 * nor an empty hand proves who placed it, where it was placed or that the original still exists.
 * The provider must withhold the whole observation until all three sources are available.
 */
record FoldRoomPlacement(Census census, Block block, Receipt receipt) {
    /** Survey the issued serial across durable carriers, including offline inventories and drops. */
    record Census(Key serial, int portable, int installed) {}

    /** The block's stamp is the retired item serial. Its lifetime comes from outside the block data. */
    record Block(GlobalPos site, Key stamp, UUID lifetime) {}

    /** Independent server receipt for a completed native placement under this specific pending intent. */
    record Receipt(UUID owner, Key consumed, GlobalPos site, UUID instance) {}

    boolean confirms(Grant grant, Entrance door) {
        if (census == null || block == null || receipt == null) return false;
        var serial = grant.issued();
        return serial.equals(census.serial) && census.portable == 0 && census.installed == 1
                && door.site().equals(block.site) && serial.equals(block.stamp)
                && grant.owner().equals(receipt.owner) && serial.equals(receipt.consumed)
                && door.site().equals(receipt.site) && door.instance().equals(receipt.instance)
                && door.instance().equals(block.lifetime);
    }
}
