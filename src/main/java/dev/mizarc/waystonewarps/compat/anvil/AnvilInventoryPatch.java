package dev.mizarc.waystonewarps.compat.anvil;

import com.github.stefvanschie.inventoryframework.abstraction.AnvilInventory;
import com.github.stefvanschie.inventoryframework.adventuresupport.TextHolder;
import com.github.stefvanschie.inventoryframework.util.version.Version;
import com.github.stefvanschie.inventoryframework.util.version.VersionMatcher;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Swaps {@link FixedAnvilInventoryImpl} into InventoryFramework's internal version-dispatch table
 * in place of IF's own (broken) {@code nms.v26_1.AnvilInventoryImpl}, so every
 * {@code AnvilGui.show()} call on Minecraft 26.1+ uses ours instead. See
 * {@link FixedAnvilInventoryImpl} for why this is necessary.
 * <p>
 * Call {@link #apply(Logger)} once, as early as possible in {@code onEnable()} - before any
 * anvil-based menu (warp naming/renaming, group create/rename, search, etc.) can possibly open.
 * <p>
 * The patch fails soft. {@link FixedAnvilInventoryImpl} is the only NMS in the plugin, so before it
 * is swapped in, {@link ClassLinkChecker} verifies that every class, field and method it uses still
 * exists in the running server. If something is gone the swap is skipped (IF's own implementation
 * stays, which may be fixed in a newer IF) and one clear warning is logged at startup, instead of
 * an error on the first click in a menu. The outcome is kept in {@link #status()}.
 *
 * @since 1.1.1
 */
public final class AnvilInventoryPatch {

    /** What {@link #apply(Logger)} ended up doing. */
    public enum Status {
        /** {@code apply} has not run yet. */
        NOT_APPLIED,
        /** Our implementation is in IF's table and its NMS references all resolve. */
        PATCHED,
        /** IF has no V26_1 entry (IF dropped it): nothing to replace. */
        NO_IF_ENTRY,
        /** Our implementation does not link against this server: IF's own stays in place. */
        NMS_MISMATCH,
        /** IF's internal table could not be read: IF changed its structure. */
        IF_STRUCTURE_CHANGED
    }

    private static volatile Status status = Status.NOT_APPLIED;
    private static volatile String detail = "";

    private AnvilInventoryPatch() {}

    public static Status status() {
        return status;
    }

    /** One line saying why {@link #status()} is what it is; empty when PATCHED. */
    public static String detail() {
        return detail;
    }

    @SuppressWarnings("unchecked")
    public static void apply(Logger logger) {
        EnumMap<Version, Class<? extends AnvilInventory>> anvilInventories;
        try {
            anvilInventories = anvilTable();
        } catch (ReflectiveOperationException | ClassCastException exception) {
            status = Status.IF_STRUCTURE_CHANGED;
            detail = exception.toString();
            logger.log(
                Level.WARNING,
                "Could not patch InventoryFramework's anvil GUI implementation. Anvil-based menus " +
                "(warp naming/renaming, group create/rename, search, etc.) may crash with " +
                "IllegalAccessError on this server version. This likely means IF's internal " +
                "structure changed and AnvilInventoryPatch needs updating.",
                exception
            );
            return;
        }

        if (!anvilInventories.containsKey(Version.V26_1)) {
            // Nothing to patch - IF dropped 26.1 support.
            status = Status.NO_IF_ENTRY;
            detail = "InventoryFramework has no V26_1 anvil entry";
            logger.info("InventoryFramework has no 26.1 anvil entry; nothing to patch.");
            return;
        }

        String problem = linkProblem(logger);
        if (problem != null) {
            status = Status.NMS_MISMATCH;
            detail = problem;
            logger.warning(
                "The anvil GUI fix does not match this server (" + problem + "). It was NOT installed. " +
                "Anvil-based menus (warp naming/renaming, group create/rename, search) will use " +
                "InventoryFramework's own implementation and may fail when opened. " +
                "FixedAnvilInventoryImpl needs updating for this Minecraft version, or InventoryFramework " +
                "needs to be a newer version that fixes this itself."
            );
            return;
        }

        anvilInventories.put(Version.V26_1, FixedAnvilInventoryImpl.class);
        status = Status.PATCHED;
        detail = "";
        logger.info(
            "Patched InventoryFramework's anvil GUI implementation for Minecraft 26.1+ " +
            "(see FixedAnvilInventoryImpl - works around an upstream IF bug: " +
            "https://github.com/stefvanschie/IF)."
        );
    }

    /**
     * Checks the patch without a player, for the CI harness: the status is PATCHED, IF's table holds
     * our class, and our implementation can build an anvil inventory. An empty list means all good.
     * It cannot open a menu for a player: that needs one (see H8).
     */
    public static List<String> selfTest() {
        List<String> problems = new ArrayList<>();
        if (status != Status.PATCHED) {
            problems.add("status is " + status + (detail.isEmpty() ? "" : " (" + detail + ")"));
        }

        try {
            Class<? extends AnvilInventory> installed = anvilTable().get(Version.V26_1);
            if (installed != FixedAnvilInventoryImpl.class) {
                problems.add("IF's V26_1 anvil entry is " + (installed == null ? "missing" : installed.getName()));
            }
        } catch (ReflectiveOperationException | ClassCastException exception) {
            problems.add("could not read IF's anvil table: " + exception);
        }

        try {
            Inventory inventory = new FixedAnvilInventoryImpl().createInventory(TextHolder.deserialize("ci"));
            if (inventory.getType() != InventoryType.ANVIL) {
                problems.add("createInventory gave a " + inventory.getType() + " inventory, not ANVIL");
            }
        } catch (Throwable throwable) {
            problems.add("createInventory threw " + throwable);
        }

        ClassLinkChecker.Report report = ClassLinkChecker.check(FixedAnvilInventoryImpl.class);
        problems.addAll(report.problems);
        problems.addAll(report.unverified);
        return problems;
    }

    /** The first thing that stops {@link FixedAnvilInventoryImpl} from working here, or null when it all resolves. */
    private static String linkProblem(Logger logger) {
        try {
            // Initialising runs the class's own static check of Slot.slot; loading it links its supertypes.
            Class.forName(
                FixedAnvilInventoryImpl.class.getName(), true, FixedAnvilInventoryImpl.class.getClassLoader()
            );
        } catch (Throwable throwable) {
            Throwable cause = throwable instanceof ExceptionInInitializerError && throwable.getCause() != null
                    ? throwable.getCause() : throwable;
            return cause.toString();
        }

        ClassLinkChecker.Report report;
        try {
            report = ClassLinkChecker.check(FixedAnvilInventoryImpl.class);
        } catch (Throwable throwable) {
            // The checker itself failed: that is no proof of a mismatch, so do not block the patch.
            logger.log(Level.INFO, "Could not verify the anvil GUI fix against this server; installing it anyway.", throwable);
            return null;
        }

        for (String note : report.unverified) {
            logger.info("Anvil GUI fix: could not read " + note);
        }
        if (report.problems.isEmpty()) return null;

        int shown = Math.min(report.problems.size(), 5);
        String first = String.join("; ", report.problems.subList(0, shown));
        return report.problems.size() > shown
                ? first + "; and " + (report.problems.size() - shown) + " more"
                : first;
    }

    @SuppressWarnings("unchecked")
    private static EnumMap<Version, Class<? extends AnvilInventory>> anvilTable() throws ReflectiveOperationException {
        Field field = VersionMatcher.class.getDeclaredField("ANVIL_INVENTORIES");
        field.setAccessible(true);
        return (EnumMap<Version, Class<? extends AnvilInventory>>) field.get(null);
    }
}
