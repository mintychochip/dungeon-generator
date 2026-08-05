package dev.dungeonlab.dungeoneer.core.model;
import java.util.List;

/** Reusable block kinds used across the generator. */
public final class BlockKinds {

    private BlockKinds() {
    }

    public static final BlockKind AIR = new BlockKind("air");
    public static final BlockKind CAVE_AIR = new BlockKind("cave_air");

    // Stone family
    public static final BlockKind STONE = new BlockKind("stone");
    public static final BlockKind COBBLESTONE = new BlockKind("cobblestone");
    public static final BlockKind STONE_BRICKS = new BlockKind("stone_bricks");
    public static final BlockKind MOSSY_STONE_BRICKS = new BlockKind("mossy_stone_bricks");
    public static final BlockKind CRACKED_STONE_BRICKS = new BlockKind("cracked_stone_bricks");
    public static final BlockKind CHISELED_STONE_BRICKS = new BlockKind("chiseled_stone_bricks");
    public static final BlockKind POLISHED_BLACKSTONE = new BlockKind("polished_blackstone");
    public static final BlockKind POLISHED_BLACKSTONE_BRICKS = new BlockKind("polished_blackstone_bricks");
    public static final BlockKind DEEPSLATE = new BlockKind("deepslate");
    public static final BlockKind DEEPSLATE_BRICKS = new BlockKind("deepslate_bricks");
    public static final BlockKind DEEPSLATE_TILES = new BlockKind("deepslate_tiles");
    public static final BlockKind TUFF = new BlockKind("tuff");
    public static final BlockKind ANDESITE = new BlockKind("andesite");
    public static final BlockKind OBSIDIAN = new BlockKind("obsidian");
    public static final BlockKind BEDROCK = new BlockKind("bedrock");

    // Wood family
    public static final BlockKind OAK_PLANKS = new BlockKind("oak_planks");
    public static final BlockKind DARK_OAK_PLANKS = new BlockKind("dark_oak_planks");
    public static final BlockKind OAK_LOG = new BlockKind("oak_log");
    public static final BlockKind DARK_OAK_LOG = new BlockKind("dark_oak_log");
    public static final BlockKind OAK_FENCE = new BlockKind("oak_fence");
    public static final BlockKind DARK_OAK_FENCE = new BlockKind("dark_oak_fence");

    // Stairs (states added by builders)
    public static final BlockKind STONE_BRICK_STAIRS = new BlockKind("stone_brick_stairs");
    public static final BlockKind COBBLESTONE_STAIRS = new BlockKind("cobblestone_stairs");
    public static final BlockKind DARK_OAK_STAIRS = new BlockKind("dark_oak_stairs");
    public static final BlockKind LADDER = new BlockKind("ladder");

    // Functional
    public static final BlockKind CHEST = new BlockKind("chest");
    public static final BlockKind SPAWNER = new BlockKind("spawner");
    public static final BlockKind DISPENSER = new BlockKind("dispenser");
    public static final BlockKind REDSTONE_WIRE = new BlockKind("redstone_wire");
    public static final BlockKind OAK_PRESSURE_PLATE = new BlockKind("oak_pressure_plate");
    public static final BlockKind STONE_PRESSURE_PLATE = new BlockKind("stone_pressure_plate");
    public static final BlockKind DARK_OAK_DOOR = new BlockKind("dark_oak_door");
    public static final BlockKind IRON_DOOR = new BlockKind("iron_door");
    public static final BlockKind IRON_BARS = new BlockKind("iron_bars");

    // Decoration / light
    public static final BlockKind TORCH = new BlockKind("torch");
    public static final BlockKind WALL_TORCH = new BlockKind("wall_torch");
    public static final BlockKind LANTERN = new BlockKind("lantern");
    public static final BlockKind SOUL_LANTERN = new BlockKind("soul_lantern");
    public static final BlockKind WHITE_BANNER = new BlockKind("white_banner");
    public static final BlockKind RED_BANNER = new BlockKind("red_banner");
    public static final BlockKind PURPLE_BANNER = new BlockKind("purple_banner");
    public static final BlockKind BOOKSHELF = new BlockKind("bookshelf");
    public static final BlockKind CARVED_PUMPKIN = new BlockKind("carved_pumpkin");

    // Hazards
    public static final BlockKind LAVA = new BlockKind("lava");
    public static final BlockKind SAND = new BlockKind("sand");

    // Organic
    public static final BlockKind GRASS_BLOCK = new BlockKind("grass_block");
    public static final BlockKind DIRT = new BlockKind("dirt");
    public static final BlockKind GRAVEL = new BlockKind("gravel");
    public static final BlockKind MOSS_BLOCK = new BlockKind("moss_block");
    public static final BlockKind VINE = new BlockKind("vine");
    public static final BlockKind BROWN_MUSHROOM = new BlockKind("brown_mushroom");
    public static final BlockKind RED_MUSHROOM = new BlockKind("red_mushroom");
    public static final BlockKind COBWEB = new BlockKind("cobweb");
    /** Every base block kind supported by the pure blueprint model. */
    public static List<BlockKind> all() {
        return List.of(
                AIR, CAVE_AIR, STONE, COBBLESTONE, STONE_BRICKS, MOSSY_STONE_BRICKS,
                CRACKED_STONE_BRICKS, CHISELED_STONE_BRICKS, POLISHED_BLACKSTONE,
                POLISHED_BLACKSTONE_BRICKS, DEEPSLATE, DEEPSLATE_BRICKS, DEEPSLATE_TILES,
                TUFF, ANDESITE, OBSIDIAN, BEDROCK, OAK_PLANKS, DARK_OAK_PLANKS, OAK_LOG,
                DARK_OAK_LOG, OAK_FENCE, DARK_OAK_FENCE, STONE_BRICK_STAIRS,
                COBBLESTONE_STAIRS, DARK_OAK_STAIRS, LADDER, CHEST, SPAWNER, DISPENSER,
                REDSTONE_WIRE, OAK_PRESSURE_PLATE, STONE_PRESSURE_PLATE, DARK_OAK_DOOR,
                IRON_DOOR, IRON_BARS, TORCH, WALL_TORCH, LANTERN, SOUL_LANTERN,
                WHITE_BANNER, RED_BANNER, PURPLE_BANNER, BOOKSHELF, CARVED_PUMPKIN,
                LAVA, SAND, GRASS_BLOCK, DIRT, GRAVEL, MOSS_BLOCK, VINE,
                BROWN_MUSHROOM, RED_MUSHROOM, COBWEB);
    }
}
