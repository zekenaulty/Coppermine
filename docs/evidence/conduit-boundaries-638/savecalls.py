"""Check the observed call sites in the mapped NeoForge development jar. No game launch or file writes."""

from pathlib import Path
import re
import subprocess
import sys

# Count bytecode offsets from the start of each named method, not Java source line numbers.
CALLS = {
    "server.MinecraftServer": {
        "tickServer": {117: "saveEverything:"},
        "saveEverything": {9: "PlayerList.saveAll:", 16: "saveAllChunks:"},
        "stopServer": {61: "PlayerList.saveAll:", 224: "saveAllChunks:"},
    },
    "server.network.ServerGamePacketListenerImpl": {
        "onDisconnect": {33: "removePlayerFromWorld:"},
        "removePlayerFromWorld": {69: "PlayerList.remove:"},
    },
    "server.players.PlayerList": {
        "remove": {1: "EventHooks.firePlayerLoggedOut:", 18: "save:(Lnet/minecraft/server/level/ServerPlayer;"},
        "save": {13: "PlayerDataStorage.save:"},
    },
    "world.entity.player.Player": {
        "addAdditionalSaveData": {25: "Inventory.save:"},
    },
    "world.level.storage.PlayerDataStorage": {
        "save": {44: "NbtIo.writeCompressed:", 87: "Util.safeReplaceFile:", 99: "EventHooks.firePlayerSavingEvent:"},
    },
    "Util": {
        "safeReplaceFile": {4: "safeReplaceOrMoveFile:", 7: "pop"},
    },
    "server.level.ChunkMap": {
        "tick": {46: "processUnloads:"},
        "processUnloads": {255: "saveChunkIfNeeded:"},
        "saveChunkIfNeeded": {75: "save:(Lnet/minecraft/world/level/chunk/ChunkAccess;"},
        "save": {
            111: "ChunkSerializer.write:", 144: 'ChunkDataEvent$Save."<init>":', 147: "IEventBus.post:",
            157: "write:(Lnet/minecraft/world/level/ChunkPos;Lnet/minecraft/nbt/CompoundTag;)Ljava/util/concurrent/CompletableFuture;",
            167: "CompletableFuture.exceptionally:",
        },
    },
    "world.level.chunk.storage.ChunkStorage": {"write": {11: "IOWorker.store:"}},
    "world.level.entity.PersistentEntitySectionManager": {
        "storeChunkSections": {96: "EntityPersistentStorage.storeEntities:", 139: "EntityPersistentStorage.storeEntities:"},
    },
    "world.level.chunk.storage.EntityStorage": {
        "storeEntities": {35: "SimpleRegionStorage.write:", 103: "SimpleRegionStorage.write:"},
    },
    "world.level.chunk.storage.SimpleRegionStorage": {"write": {6: "IOWorker.store:"}},
    "world.level.chunk.storage.IOWorker": {"runStore": {9: "RegionFileStorage.write:"}},
}


def main(jar):
    if not jar.is_file() or jar.name != "neoforge-21.1.268.jar":
        sys.exit("Use the mapped neoforge-21.1.268.jar produced by the pinned build")
    classes = ["net.minecraft." + key for key in CALLS]
    output = subprocess.check_output(["javap", "-p", "-c", "-classpath", str(jar), *classes], text=True)
    bodies = {}
    current = None
    for line in output.splitlines():
        owner = re.match(r"^[^ ]+ .*?\bclass net\.minecraft\.([\w.]+)", line)
        if owner:
            current = owner[1]
            block = None
        elif current and re.match(r"^  \S", line):
            name = re.search(r" (\w+)\(", line)
            block = None
            if name:
                block = {}
                bodies.setdefault((current, name[1]), []).append(block)
        elif current and block is not None:
            instruction = re.match(r"^\s+(\d+):\s+(.*)", line)
            if instruction:
                block[int(instruction[1])] = instruction[2]
    checked = 0
    for owner, methods in CALLS.items():
        for method, expected in methods.items():
            matches = []
            for code in bodies.get((owner, method), ()):
                if all((code.get(pc) == value if value == "pop" else value in code.get(pc, ""))
                       for pc, value in expected.items()):
                    matches.append(code)
            if len(matches) != 1:
                sys.exit(f"Review {owner}.{method} in the pinned build, expected {expected}")
            checked += len(expected)
    print(f"Checked {checked} instructions in {len(CALLS)} classes")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
