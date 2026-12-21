package dev.zythis.coppermine;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.structure.*;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.neoforged.neoforge.gametest.*;

@GameTestHolder("coppermine") @PrefixGameTestTemplate(false)
public final class SurveyFoundationGameTests {
    @GameTest(template="test_room")
    public static void finalSupportPassRestoresBottomAirWithoutReplacingBuildingOrWater(GameTestHelper h){
        var l=h.getLevel();var p=h.absolutePos(new BlockPos(2,3,2));var floor=p.getY();
        for(var at:BlockPos.betweenClosed(p.offset(0,-3,0),p.offset(3,0,3)))l.setBlockAndUpdate(at,Blocks.AIR.defaultBlockState());
        l.setBlockAndUpdate(p.above(),Blocks.OAK_PLANKS.defaultBlockState());
        l.setBlockAndUpdate(p.east(),Blocks.COBBLESTONE.defaultBlockState());
        l.setBlockAndUpdate(p.south(),Blocks.WATER.defaultBlockState());
        var box=new BoundingBox(p.getX(),floor-3,p.getZ(),p.getX()+3,floor,p.getZ()+3);
        var clip=new BoundingBox(p.getX(),floor-3,p.getZ(),p.getX()+1,floor,p.getZ()+3);
        int n=SurveyFoundationPiece.support(l,box,floor,clip);
        h.assertTrue(n>0&&l.getBlockState(p).is(Blocks.DIRT)&&l.getBlockState(p.below(3)).is(Blocks.DIRT),"covered floor still has air below it");
        h.assertTrue(l.getBlockState(p.east()).is(Blocks.COBBLESTONE)&&l.getBlockState(p.above()).is(Blocks.OAK_PLANKS)&&l.getBlockState(p.south()).is(Blocks.WATER),"support replaced architecture or fluid");
        h.assertTrue(l.getBlockState(p.offset(1,0,1)).is(Blocks.GRASS_BLOCK)&&l.getBlockState(p.east(2)).isAir(),"grass cap or chunk clipping changed");
        h.assertTrue(SurveyFoundationPiece.support(l,box,floor,clip)==0,"support pass was not idempotent");
        var piece=new SurveyFoundationPiece(box,floor);var copy=new SurveyFoundationPiece(piece.createTag(StructurePieceSerializationContext.fromLevel(l)));
        h.assertTrue(copy.getBoundingBox().equals(piece.getBoundingBox()),"foundation serialization changed bounds");h.succeed();
    }
}
