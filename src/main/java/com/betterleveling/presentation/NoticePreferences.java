package com.betterleveling.presentation;

import com.betterleveling.bridge.ServerContextHolder;
import com.betterleveling.core.cosmetic.CosmeticToggle;
import com.betterleveling.core.cosmetic.Loadout;
import com.betterleveling.core.service.PlayerSnapshot;
import net.minecraft.server.level.ServerPlayer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/** The optional level and challenge notices, which players switch on and off in Better-UI. Server thread only. */
public final class NoticePreferences {

    static final String POPUP = "level.popup";
    static final String EFFECTS = "level.effects";
    static final String GAINS = "level.gains";
    static final String UNLOCKS = "level.unlocks";
    static final String PLAYER_MESSAGES = "level.player_messages";
    static final String CHALLENGE_DONE = "challenge.done";
    static final String CHALLENGE_BAR = "challenge.bar";

    private static final Logger LOG = LoggerFactory.getLogger(NoticePreferences.class);
    private static final List<String> KINDS = List.of(
            POPUP, EFFECTS, GAINS, UNLOCKS, PLAYER_MESSAGES, CHALLENGE_DONE, CHALLENGE_BAR);

    public static final NoticePreferences BETTER_UI = new NoticePreferences("com.senne.betterui.Notices");

    /** show is null in a Better-UI that cannot draw notices itself. */
    private record Api(MethodHandle wants, MethodHandle set, MethodHandle show) {
    }

    // Null when Better-UI is missing or older than its notice settings.
    private final Api api;
    private boolean failureLogged;

    NoticePreferences(String className) {
        api = find(className);
    }

    /** Every kind that this version obeys and whether the player gets it now; Better-UI finds this by reflection. */
    public static Map<String, Boolean> notices(ServerPlayer player) {
        Loadout loadout = ServerContextHolder.current()
                .flatMap(context -> context.leveling().snapshot(player.getUUID()))
                .map(PlayerSnapshot::loadout)
                .orElse(Loadout.EMPTY);
        return BETTER_UI.states(player, loadout);
    }

    Map<String, Boolean> states(ServerPlayer player, Loadout loadout) {
        return KINDS.stream().collect(Collectors.toUnmodifiableMap(kind -> kind,
                kind -> wants(player, loadout, kind)));
    }

    /** Whether Better-UI keeps the choices; without it the saved loadout decides. */
    boolean available() {
        return api != null;
    }

    /** Whether Better-UI keeps the choice for this wardrobe switch; if not, the saved loadout does. */
    public boolean keeps(CosmeticToggle toggle) {
        return available() && !kinds(toggle).isEmpty();
    }

    /** Whether others may see this player's firework; only a switch saved before Better-UI hides it from them. */
    boolean sharesFirework(ServerPlayer player, Loadout loadout) {
        return loadout.enabled(CosmeticToggle.LEVEL_UP_EFFECTS) || wants(player, loadout, EFFECTS);
    }

    /** Whether this viewer sees fireworks; without Better-UI everybody nearby does. */
    boolean seesFireworks(ServerPlayer viewer, Loadout loadout) {
        return !available() || wants(viewer, loadout, EFFECTS);
    }

    /** What the wardrobe shows: on while the player gets at least one of the kinds behind the switch. */
    public boolean enabled(ServerPlayer player, Loadout loadout, CosmeticToggle toggle) {
        List<String> kinds = kinds(toggle);
        return kinds.isEmpty() ? loadout.enabled(toggle)
                : kinds.stream().anyMatch(kind -> wants(player, loadout, kind));
    }

    /** Saves every kind behind the switch; throws when that fails, so the menu does not claim that it worked. */
    public void set(ServerPlayer player, CosmeticToggle toggle, boolean on) {
        for (String kind : kinds(toggle)) {
            try {
                api.set().invokeExact(player, kind, on);
            } catch (Throwable failure) {
                throw new IllegalStateException("Better-UI could not save the choice for " + kind, failure);
            }
        }
    }

    /** Whether the player's own mod draws this notice; only ask when they want it. */
    boolean show(ServerPlayer player, String kind, String json) {
        if (api == null || api.show() == null) {
            return false;
        }
        try {
            return (boolean) api.show().invokeExact(player, kind, json);
        } catch (Throwable failure) {
            LOG.warn("Better-UI could not show a {} notice", kind, failure);
            return false;
        }
    }

    boolean wants(ServerPlayer player, Loadout loadout, String kind) {
        boolean saved = saved(loadout, kind);
        if (api == null) {
            return saved;
        }
        try {
            return (boolean) api.wants().invokeExact(player, kind, saved);
        } catch (Throwable failure) {
            if (!failureLogged) {
                failureLogged = true;
                LOG.warn("Better-UI could not tell which level notices a player wants", failure);
            }
            return saved;
        }
    }

    // The saved switch stays as it was, so the older choice still counts after quiet mode or without Better-UI.
    private static boolean saved(Loadout loadout, String kind) {
        return Arrays.stream(CosmeticToggle.values())
                .filter(toggle -> kinds(toggle).contains(kind))
                .allMatch(loadout::enabled);
    }

    private static List<String> kinds(CosmeticToggle toggle) {
        return switch (toggle) {
            case SEE_OTHER_TRAILS -> List.of();
            case LEVEL_UP_EFFECTS -> List.of(POPUP, EFFECTS);
            case XP_ACTIONBAR -> List.of(GAINS);
            case CHALLENGE_BOSSBAR -> List.of(CHALLENGE_BAR);
        };
    }

    private static MethodHandle findShow(MethodHandles.Lookup lookup, Class<?> notices) throws IllegalAccessException {
        try {
            return lookup.findStatic(notices, "show",
                    MethodType.methodType(boolean.class, ServerPlayer.class, String.class, String.class));
        } catch (NoSuchMethodException older) {
            return null;
        }
    }

    private static Api find(String className) {
        try {
            Class<?> notices = Class.forName(className);
            MethodHandles.Lookup lookup = MethodHandles.publicLookup();
            return new Api(
                    lookup.findStatic(notices, "wants",
                            MethodType.methodType(boolean.class, ServerPlayer.class, String.class, boolean.class)),
                    lookup.findStatic(notices, "set",
                            MethodType.methodType(void.class, ServerPlayer.class, String.class, boolean.class)),
                    findShow(lookup, notices));
        } catch (ClassNotFoundException absent) {
            return null;
        } catch (ReflectiveOperationException | LinkageError incompatible) {
            LOG.warn("Better-UI has an unsupported notice API, its level switches do nothing", incompatible);
            return null;
        }
    }
}
