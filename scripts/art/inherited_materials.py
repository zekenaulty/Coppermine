"""Give each omission a review action without implying it shipped or is approved."""


def inherited_step(namespace, name, reason):
    """Only called for missing paths in a verified layered export.

    The exporter supplies the reason. Names refine the review queue, never
    change coverage, and do not authorize spending or replacing a source.
    """
    if reason == "invisible placeholder":
        return "Keep transparent placeholder"
    if namespace == "mycraft" and name == "block/conduit_shaft" and reason == "native 64x mechanism":
        return "Keep shipped 64x artwork"
    if namespace in {"minecraft", "create"} and name.startswith("trims/"):
        return "Keep trim masks and palettes"
    if namespace == "minecraft":
        if name == "item/filled_map_markings":
            return "Keep live map color mask"
        if name in {"entity/bee/bee_stinger", "entity/fishing_hook"}:
            return "Keep small visibility cues"
        if name in {"entity/enderman/enderman_eyes", "entity/enderdragon/dragon_eyes",
                    "entity/breeze/breeze_eyes", "entity/phantom_eyes", "entity/spider_eyes",
                    "entity/warden/warden_bioluminescent_layer", "entity/warden/warden_heart",
                    "entity/warden/warden_pulsating_spots_1", "entity/warden/warden_pulsating_spots_2"}:
            return "Keep emissive body passes"
        if name in {"entity/enderdragon/dragon_exploding", "entity/wither/wither_armor",
                    "entity/breeze/breeze_wind", "entity/trident_riptide"}:
            return "Keep moving effect masks"
        if name in {"entity/end_gateway_beam", "entity/beacon_beam", "entity/end_crystal/end_crystal_beam",
                    "entity/guardian_beam", "entity/end_portal"}:
            return "Keep beam and portal passes"
        if name in {"entity/conduit/wind", "entity/conduit/wind_vertical"}:
            return "Keep fixed-height wind masks"
        if name.startswith(("entity/banner/", "entity/shield/")):
            return "Keep dye masks"
        if name.startswith(("colormap/", "effect/")) or name == "misc/white":
            return "Keep renderer inputs"
        if name.startswith(("entity/player/", "font/", "gui/title/", "gui/realms/")):
            return "Keep player, font or title assets"
        if name.startswith(("block/debug", "block/structure_block", "item/light_")):
            return "Keep editor indicators"
        if name.startswith(("block/destroy_stage_", "block/water_overlay", "entity/iron_golem/iron_golem_crackiness_",
                            "entity/wolf/wolf_armor_crackiness_", "gui/sprites/hud/crosshair",
                            "gui/sprites/boss_bar/notched_")):
            return "Keep renderer masks"
        if name.startswith(("gui/sprites/realm_status/", "gui/sprites/player_list/")):
            return "Keep service indicators"
        if name in {"map/decorations/player_off_map", "map/decorations/player_off_limits"}:
            return "Keep map distance dots"
        if name.startswith("environment/"):
            return "Review sky and weather"
        if name.startswith("misc/"):
            return "Review full-screen effect or overlay"
        if name.startswith("entity/"):
            return "Trace model or effect layers"
        if name.startswith("item/empty_"):
            return "Check empty slot contrast"
        if name.startswith("item/filled_map"):
            return "Review inventory map and runtime tint"
    if namespace == "create":
        if name.startswith(("gui/title/", "gui/platform_icons/")) or name == "gui/logo":
            return "Keep branding and panorama"
        if name.startswith("special/"):
            return "Keep selection masks"
        if name in {"entity/super_glue/slime", "misc/package_blur"}:
            return "Check translucent effect in motion"
        if name.startswith("particle/"):
            return "Review particle neighbors and alpha"
        if name in {"gui/icons", "gui/trainmap_sprite_sheet"}:
            return "Trace state atlas and runtime tints"
        if name.startswith("ponder/"):
            return "Confirm active Ponder consumer"
    if namespace in {"create", "minecraft"} and name.startswith("map/"):
        return "Review map scale and orientation"
    if namespace == "ftbquests":
        if name in {"gui/pin", "gui/hidden", "gui/link", "gui/emergency_items", "gui/guide",
                    "gui/shop", "gui/collect_rewards"}:
            return "Keep quest theme tint masks"
        if name == "gui/dependency":
            return "Keep quest dependency line"
        if name in {"gui/burger", "gui/chest", "gui/jei/quest", "gui/search"}:
            return "Confirm active model or icon consumer"
        if name.startswith("shapes/"):
            return "Keep quest shape masks"
        if name in {"block/barrier_open", "block/barrier_open_ctm"}:
            return "Review connected pair together"
    if namespace == "ftbchunks":
        if name.endswith(("_palette", "_mask", "_border")) or name in {"waypoint_beam", "checkered", "force_loaded"}:
            return "Keep map renderer inputs"
        if name in {"waypoint_default", "waypoint_default_outside", "waypoint_death"}:
            return "Keep waypoint tint masks"
        if name in {"waypoint_death_old", "waypoint_home", "waypoint_spawn", "waystone"}:
            return "Confirm active model or icon consumer"
        return "Check minimap tint and visibility"
    if namespace == "ftblibrary" and name in {"icons/color_blank", "gui/rgbcolorwheel"}:
        return "Keep color picker inputs"
    if namespace == "ftblibrary" and name in {"gui/background", "gui/missing_image"}:
        return "Keep sliced background or fallback"
    if namespace in {"curios", "ftbteams"} or (namespace, name) == ("ftblibrary", "gui/entity"):
        return "Confirm active model or icon consumer"
    if namespace == "lootr" and name == "logo":
        return "Keep branding and panorama"
    if namespace == "jei" and name in {"jei/gui/debug", "gui/sprites/exclusion_area_shadow"}:
        return "Keep debug or exclusion layer"
    if name.startswith("gui/"):
        return "Check UI state, tint and visibility"
    return "Review inherited resource"
