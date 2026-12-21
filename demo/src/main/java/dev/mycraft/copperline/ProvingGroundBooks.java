package dev.mycraft.copperline;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.network.Filterable;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.WritableBookContent;
import net.minecraft.world.item.component.WrittenBookContent;

/**
 * The Proving Ground's six guides, on the Drafting Hall's lecterns and in every visitor's kit, and the writable ledger
 * on each showcase plot. Every command a guide shows is listed in {@link #EXAMPLES}; a GameTest parses each one.
 */
public final class ProvingGroundBooks {
    private ProvingGroundBooks() {}

    static final String AUTHOR = "Copperline QA";
    static final String LUMBER_MILL = "mycraft:village/works/lumber_mill";
    static final String GO = "/coppermine qa go", LEAVE = "/coppermine qa leave", STATUS = "/coppermine qa",
        VILLAGE = "/coppermine qa village", HALL = "/coppermine qa hall", DUNGEONS = "/coppermine qa dungeons",
        GOTO = "/coppermine qa goto " + LUMBER_MILL,
        BOOKS = "/coppermine qa books", REBUILD_VILLAGE = "/coppermine qa rebuild village",
        RESTYLE_VILLAGE = "/coppermine qa rebuild village sky", REBUILD_SHOWCASE = "/coppermine qa rebuild showcase",
        REBUILD_PLOT = "/coppermine qa rebuild plot " + LUMBER_MILL,
        SELECT = "/coppermine qa select", SELECT_NAMED = "/coppermine qa select " + LUMBER_MILL,
        EXPORT = "/coppermine qa export", EXPORT_NEW = "/coppermine qa export mycraft:village/homes/my_cottage",
        LIVE = "/coppermine qa live", LIVE_NAMED = "/coppermine qa live " + LUMBER_MILL, OVERRIDES = "/coppermine qa overrides",
        REVERT = "/coppermine qa revert " + LUMBER_MILL, IMPORT = "/coppermine qa import",
        WAND = "/we wand", POS1 = "/we sel pos1", POS2 = "/we sel pos2", EXPAND = "/we sel expand 2 up", SHOW = "/we sel show",
        CLEAR = "/we sel clear", SET = "/we set stone_bricks", REPLACE = "/we replace cobblestone mossy_cobblestone",
        WALLS = "/we walls spruce_planks", COPY = "/we copy", PASTE = "/we paste --preview", CONFIRM = "/we paste confirm",
        ROTATE = "/we rotate 90", UNDO = "/we undo", REDO = "/we redo",
        CONNECTORS = "/we meta template connectors " + LUMBER_MILL, PALETTE = "/we palette apply village_style/sky",
        SAVE = "/we template save village/homes my_cottage";
    /** Every command the guides print, for the GameTest that parses them. */
    public static final List<String> EXAMPLES = List.of(GO, LEAVE, STATUS, VILLAGE, HALL, DUNGEONS, GOTO, BOOKS, REBUILD_VILLAGE, RESTYLE_VILLAGE,
        REBUILD_SHOWCASE, REBUILD_PLOT, SELECT, SELECT_NAMED, EXPORT, EXPORT_NEW, LIVE, LIVE_NAMED, OVERRIDES, REVERT, IMPORT,
        WAND, POS1, POS2, EXPAND, SHOW, CLEAR, SET, REPLACE, WALLS, COPY, PASTE, CONFIRM, ROTATE, UNDO, REDO, CONNECTORS, PALETTE, SAVE);

    private record Guide(String title, String[] sign, String[][] pages) {}

    private static final List<Guide> GUIDES = List.of(
        new Guide("Proving Ground", new String[] {"Guide 1", "Proving Ground", "start here"}, new String[][] {
            {"Welcome", "Build a village workshop or edit an Underworks court here in Creative. You have a separate inventory here. Your survival inventory, ender chest and game mode are restored when you leave."},
            {"Getting around", VILLAGE + " goes to the village plaza. " + HALL + " goes to this Drafting Hall. " + GOTO + " goes to one building in the showcase."},
            {"Leaving", LEAVE + " or a Proving Gate used with an empty hand takes you back where you came from. Team home gates and /coppermine home work from here too. " + GO + " comes back in."},
            {"The village", "North of the hall stands one village of the largest size, on flat grass at y 0, so every foundation, path and lamp shows how it meets the ground."},
            {"Restyling", REBUILD_VILLAGE + " clears it and lays it out again. " + RESTYLE_VILLAGE + " uses the Sky Island style and a new seed; also stone, ocean or plain."},
            {"The showcase", "South of the hall every village building stands alone, unstyled and unrotated, at the height a village gives it, 20 blocks from its neighbours, one row per pool."},
            {"The dungeon wing", DUNGEONS + " shows the six courts. Pick one, walk in from its table and edit the marked room. The seal holds its encounter. Keep the seal and its facing when changing the floor plan."},
            {"Review a court", "Press Try room at the Schematic Table. In the copy, check the entrance clue, controls and cover. Use Return to plot, write your findings in the ledger and press Export to send the room with your notes."},
            {"Survey markers", "Four blue survey markers stand one block outside the corners of each template box, linked into a ring. Their lines trace the box: the space between the markers, from its lowest layer to its highest. The Schematic Table in front exports it without commands."},
            {"Ledgers", "A lectern in front of each plot holds its ledger: template id, size, corners, owner script and pools. Take it, add notes on the last page, put it back. Exports carry the notes."},
            {"Rebuilding", REBUILD_SHOWCASE + " resets every plot from the current templates. " + REBUILD_PLOT + " resets one. Export first: a rebuild throws edits away."},
            {"More books", "Selecting, Editing, Exporting and Live Templates cover the WorldEdit side; Survey Markers covers the markers and tables. " + BOOKS + " gives all six again. " + STATUS + " shows what is built and where files go."}}),
        new Guide("Selecting", new String[] {"Guide 2", "Selecting", "the box"}, new String[][] {
            {"The wand", "WorldEdit works while you carry the WorldEdit Wand, three sticks in a column. Your kit has one; " + WAND + " gives a spare. Its commands start with /we."},
            {"Corners", "Left-click a block with the wand to set pos1 and right-click another for pos2. The selection is the box between them, both corner blocks included."},
            {"By command", POS1 + " and " + POS2 + " set a corner on the block you look at. " + SHOW + " draws the outline through walls. " + CLEAR + " forgets it."},
            {"A whole plot", SELECT + " selects the plot you stand in: exactly its template box, the space between the survey markers. From anywhere: " + SELECT_NAMED + ". Or press Select on the plot's Schematic Table."},
            {"Growing", "A building that needs more room: select the plot, then " + EXPAND + " adds two layers on top. Also north, south, east, west and down. Keep the entrance jigsaw inside."},
            {"Check it", "Before exporting, look at the outline. Everything inside is saved, air included; structure voids, the invisible gaps, are not."}}),
        new Guide("Editing", new String[] {"Guide 3", "Editing", "WorldEdit"}, new String[][] {
            {"By hand", "Creative building works as usual inside a plot. Break and place freely; the showcase is yours to change."},
            {"Fill and swap", SET + " fills the selection. " + REPLACE + " swaps one block for another. " + WALLS + " builds only the walls."},
            {"Undo", UNDO + " takes back the last WorldEdit change, " + REDO + " puts it back. Twenty steps are kept. Hand edits are not undone this way."},
            {"Copy and paste", COPY + " copies the selection. " + PASTE + " shows where it lands; " + CONFIRM + " places it. " + ROTATE + " turns the clipboard a quarter turn."},
            {"Jigsaws", "Jigsaw blocks are how a village joins pieces. The building_entrance jigsaw sits at the door, facing the street, at the height of the street. Keep it. " + CONNECTORS + " lists them."},
            {"The ground", "Grass is y 0. The ledger says where the template's first layer sits against it. Blocks below y 0 are foundations; air above clears the site when a village places it."},
            {"Plain look", "Build in the plain oak and cobblestone look. World styles repaint wood and stone families later. To preview one, " + PALETTE + " repaints the selection; undo puts it back."},
            {"Limits", "Village buildings stay within 16 blocks of height above the street. The works quarter and industry keep their own palette."}}),
        new Guide("Exporting", new String[] {"Guide 4", "Exporting", "for the agent"}, new String[][] {
            {"Export", EXPORT + " saves your selection, or the plot you stand in, as that plot's template. It writes the game folder's qa/exports/<namespace>/<path>.nbt and a .json beside it."},
            {"The json", "It holds the template id, size, corners, height in a village, your ledger notes, every block that differs from the shipped template, and the script that builds it."},
            {"New buildings", "Select it and give a new id: " + EXPORT_NEW + ". The agent adds new buildings to a village pool."},
            {"Hand-off", "Tell the agent: pick up my Proving Ground exports. " + STATUS + " prints the full path of the folder. The agent ports the change, runs the tests and opens a pull request."},
            {"Scripts", "Most Copperline buildings are written by Python scripts. A changed nbt alone is lost the next time its script runs, so the agent folds your block changes into the script."},
            {"Vanilla houses", "Plains houses are Minecraft's own. The agent can ship your version as an override, or copy it into Copperline's pools."},
            {"History", "Every export is also copied to qa/history/<time>/, so an older version is never lost."},
            {"Also", SAVE + " still saves a WorldEdit template under mycraft:. The qa commands add the ledger, the diff and the plot's id."}}),
        new Guide("Live Templates", new String[] {"Guide 5", "Live Templates", "no restart"}, new String[][] {
            {"Live", LIVE + " exports and publishes: the template in this world save is replaced at once. Villages generated after that use your version, with no restart and no new jar."},
            {"Where", "Live templates live in the world save's generated folder and apply in every dimension of this save. Other saves keep the shipped buildings."},
            {"New villages", "Villages already generated keep their blocks. " + REBUILD_VILLAGE + " lays out the village here again with your version, or explore new land."},
            {"From the agent", "The agent can drop nbt files into qa/inbox/<namespace>/<path>.nbt. " + IMPORT + " publishes them all live and rebuilds their plots."},
            {"Listing", OVERRIDES + " lists every live template and marks those identical to the shipped one."},
            {"Reverting", REVERT + " removes the live version and goes back to the shipped template. Once a jar with the change is installed, revert, so later updates come through."},
            {"Careful", "Live templates change every village this world generates from now on. Keep live templates to the test world, and tell the agent which ones are live."}}),
        new Guide("Survey Markers", new String[] {"Guide 6", "Survey Markers", "no commands"}, new String[][] {
            {"Markers", "A Survey Marker is a small blue post; four craft from one lapis lazuli and a stick. Stand one a block outside each corner of a building, on the ground beside it."},
            {"Linking", "Use a marker with an empty hand and press Link in line. It links to the nearest marker in line east or west, and north or south, up to 64 blocks off and 16 up or down. Each marker takes one link per axis, so four corners make one ring. Linked markers draw a blue line between them."},
            {"The box", "Linked markers frame the space strictly between them, so the markers are never saved. They must span both directions with at least one block between them."},
            {"Down", "Down is how many layers below the markers the box starts: foundations, cellars, the dirt under a path. 0 starts at the markers' own layer; a negative Down starts above it."},
            {"Height", "Height counts layers from the markers' own layer up. Auto height reaches the tallest block inside instead, and grows as you build. A white line at each marker shows Down and Height."},
            {"One name", "A linked group shares one schematic name: its template id, such as village/homes/my_cottage. Copperline's namespace is assumed; write minecraft: in front for vanilla houses. Save on any marker sets the whole group."},
            {"The table", "A Schematic Table, from a crafting table, paper and lapis lazuli, frames the marker group nearest it when placed. Its screen shows the box and holds the buttons. Link markers picks the nearest group again."},
            {"Buttons", "Select makes the box your WorldEdit selection. Export writes it to qa/exports with its diff and the ledger notes, like " + EXPORT + ". Go live also publishes it, like " + LIVE + ". Revert drops the live version. Rebuild resets a showcase plot."},
            {"The showcase", "Every showcase plot has its four markers and a table beside the ledger, named after the template. Edit the building, then press Export or Go live on its table."},
            {"Unlinking", "Unlink on a marker drops its links; breaking it does the same. Markers break at a touch. Operators only may export or publish on a shared server."}}));

    /** The six guides as written books, in hall order. */
    public static List<ItemStack> guides() {
        var out = new ArrayList<ItemStack>();
        for (var guide : GUIDES) {
            var pages = new ArrayList<Filterable<Component>>();
            for (var page : guide.pages()) Journal.page(pages, page[0], page[1]);
            var book = new ItemStack(Items.WRITTEN_BOOK);
            book.set(DataComponents.WRITTEN_BOOK_CONTENT, new WrittenBookContent(Filterable.passThrough(guide.title()), AUTHOR, 0, pages, true));
            out.add(book);
        }
        return out;
    }

    static String[] signLines(int guide) { return GUIDES.get(guide).sign(); }

    /** A plot's ledger: what the template is and where, then blank pages for notes that exports carry along. */
    public static ItemStack ledger(ProvingGroundSite.Plot plot, int floor) {
        var box = plot.box();
        var pages = new ArrayList<Filterable<String>>();
        pages.add(Filterable.passThrough("LEDGER\n" + plot.entry().title() + "\n\n" + plot.template() + "\n\nGroup: " + plot.entry().group()
            + "\nSize: " + plot.size().getX() + " x " + plot.size().getY() + " x " + plot.size().getZ()));
        pages.add(Filterable.passThrough("Box corners\nmin " + box.minX() + " " + box.minY() + " " + box.minZ()
            + "\nmax " + box.maxX() + " " + box.maxY() + " " + box.maxZ()
            + "\n\nFirst layer: " + height(plot.offset()) + "\nGround: y " + floor));
        pages.add(Filterable.passThrough("Built by\n" + ProvingGroundTemplates.owner(plot.template()).summary()
            + "\n\nPools\n" + (plot.entry().pools().isEmpty() ? "placed by name" : String.join("\n", plot.entry().pools().stream().map(Object::toString).toList()))));
        pages.add(Filterable.passThrough("NOTES\nWrite below and on new pages. " + EXPORT + " sends them with the building.\n\n"));
        var book = new ItemStack(Items.WRITABLE_BOOK);
        book.set(DataComponents.WRITABLE_BOOK_CONTENT, new WritableBookContent(pages));
        book.set(DataComponents.CUSTOM_NAME, Component.literal("Ledger: " + plot.entry().title()));
        return book;
    }

    static String height(int offset) {
        return offset == 0 ? "at ground level" : offset < 0 ? (-offset) + " below ground" : offset + " above ground";
    }
}
