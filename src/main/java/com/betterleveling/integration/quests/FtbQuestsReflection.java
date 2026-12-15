package com.betterleveling.integration.quests;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.stream.Stream;

/** Every FTB Quests and Architectury member Better Leveling touches, resolved by name (verified against ftb-quests 2100.1.4, 2101.1.41 and 2111.1.5, both loaders). */
final class FtbQuestsReflection {

    static final String SERVER_QUEST_FILE = "dev.ftb.mods.ftbquests.quest.ServerQuestFile";
    static final String BASE_QUEST_FILE = "dev.ftb.mods.ftbquests.quest.BaseQuestFile";
    static final String QUEST_OBJECT_BASE = "dev.ftb.mods.ftbquests.quest.QuestObjectBase";
    static final String QUEST_OBJECT = "dev.ftb.mods.ftbquests.quest.QuestObject";
    static final String QUEST = "dev.ftb.mods.ftbquests.quest.Quest";
    static final String CHAPTER = "dev.ftb.mods.ftbquests.quest.Chapter";
    static final String TEAM_DATA = "dev.ftb.mods.ftbquests.quest.TeamData";
    static final String OBJECT_COMPLETED_EVENT = "dev.ftb.mods.ftbquests.events.ObjectCompletedEvent";
    static final String QUEST_EVENT = "dev.ftb.mods.ftbquests.events.ObjectCompletedEvent$QuestEvent";
    static final String OBJECT_PROGRESS_EVENT = "dev.ftb.mods.ftbquests.events.ObjectProgressEvent";
    static final String CLEAR_FILE_CACHE_EVENT = "dev.ftb.mods.ftbquests.events.ClearFileCacheEvent";
    static final String ARCH_EVENT = "dev.architectury.event.Event";
    static final String ARCH_EVENT_ACTOR = "dev.architectury.event.EventActor";
    static final String ARCH_EVENT_RESULT = "dev.architectury.event.EventResult";

    private final Class<?> questClass;
    private final Class<?> eventActorClass;
    //? if >=1.21.11 {
    /*private final Method serverFileExists;
    private final Method serverFileInstance;
    *///?} else {
    private final Field serverFileInstance;
    //?}
    private final Method getAllChapters;
    private final Method chapterQuests;
    private final Method objectId;
    private final Method objectCode;
    private final Method objectTitle;
    private final Method questDependencies;
    private final Method fileTeamData;
    private final Method teamIsCompleted;
    private final Method teamDependenciesComplete;
    //? if >=1.21.1
    private final Method teamExcluded;
    private final Method questVisible;
    private final Method questEventQuest;
    private final Method progressEventOnlineMembers;
    private final Field questCompletedEvent;
    private final Field clearFileCacheEvent;
    private final Method eventRegister;
    private final Method eventUnregister;
    private final Method eventResultPass;

    private FtbQuestsReflection(ClassLoader loader) throws ReflectiveOperationException {
        Class<?> serverFile = load(loader, SERVER_QUEST_FILE);
        Class<?> baseFile = load(loader, BASE_QUEST_FILE);
        Class<?> objectBase = load(loader, QUEST_OBJECT_BASE);
        Class<?> questObject = load(loader, QUEST_OBJECT);
        Class<?> chapter = load(loader, CHAPTER);
        Class<?> teamData = load(loader, TEAM_DATA);
        Class<?> completedEvent = load(loader, OBJECT_COMPLETED_EVENT);
        Class<?> questEvent = load(loader, QUEST_EVENT);
        Class<?> progressEvent = load(loader, OBJECT_PROGRESS_EVENT);
        Class<?> clearCacheEvent = load(loader, CLEAR_FILE_CACHE_EVENT);
        Class<?> archEvent = load(loader, ARCH_EVENT);
        Class<?> eventResult = load(loader, ARCH_EVENT_RESULT);
        questClass = load(loader, QUEST);
        eventActorClass = load(loader, ARCH_EVENT_ACTOR);

        //? if >=1.21.11 {
        /*serverFileExists = staticMethod(serverFile, "exists", boolean.class);
        serverFileInstance = staticMethod(serverFile, "getInstance", serverFile);
        *///?} else {
        serverFileInstance = staticField(serverFile, "INSTANCE", serverFile);
        //?}
        getAllChapters = method(baseFile, "getAllChapters", List.class);
        chapterQuests = method(chapter, "getQuests", List.class);
        objectId = method(objectBase, "getId", long.class);
        objectCode = method(objectBase, "getCodeString", String.class);
        objectTitle = method(objectBase, "getTitle", Component.class);
        questDependencies = method(questClass, "streamDependencies", Stream.class);
        //? if >=1.21.1 {
        fileTeamData = method(baseFile, "getTeamData", Optional.class, Player.class);
        //?} else {
        /*fileTeamData = method(baseFile, "getOrCreateTeamData", teamData, net.minecraft.world.entity.Entity.class);
        *///?}
        teamIsCompleted = method(teamData, "isCompleted", boolean.class, questObject);
        teamDependenciesComplete = method(teamData, "areDependenciesComplete", boolean.class, questClass);
        //? if >=1.21.1
        teamExcluded = method(teamData, "isExcludedByOtherQuestline", boolean.class, questObject);
        questVisible = method(questClass, "isVisible", boolean.class, teamData);
        questEventQuest = method(questEvent, "getQuest", questClass);
        progressEventOnlineMembers = method(progressEvent, "getOnlineMembers", List.class);
        questCompletedEvent = staticField(completedEvent, "QUEST", archEvent);
        clearFileCacheEvent = staticField(clearCacheEvent, "EVENT", archEvent);
        eventRegister = method(archEvent, "register", void.class, Object.class);
        eventUnregister = method(archEvent, "unregister", void.class, Object.class);
        eventResultPass = staticMethod(eventResult, "pass", eventResult);
    }

    /** Resolves every member without initializing FTB classes; throws naming the first missing one. */
    static FtbQuestsReflection resolve(ClassLoader loader) throws ReflectiveOperationException {
        return new FtbQuestsReflection(loader);
    }

    /** The loaded server quest file, or null before FTB loaded it. */
    Object serverFile() {
        //? if >=1.21.11 {
        /*return (boolean) invoke(serverFileExists, null) ? invoke(serverFileInstance, null) : null;
        *///?} else {
        return staticValue(serverFileInstance);
        //?}
    }

    List<QuestGraph.Node> nodes(Object file) {
        List<QuestGraph.Node> nodes = new ArrayList<>();
        for (Object chapter : (List<?>) invoke(getAllChapters, file)) {
            for (Object quest : (List<?>) invoke(chapterQuests, chapter)) {
                String code = questCode(quest);
                String title = QuestGraph.plainTitle(((Component) invoke(objectTitle, quest)).getString(), code);
                nodes.add(new QuestGraph.Node(questId(quest), code, title, dependencyIds(quest), quest));
            }
        }
        return nodes;
    }

    long questId(Object quest) {
        return (long) invoke(objectId, quest);
    }

    String questCode(Object quest) {
        return (String) invoke(objectCode, quest);
    }

    Optional<?> teamData(Object file, ServerPlayer player) {
        //? if >=1.21.1 {
        return (Optional<?>) invoke(fileTeamData, file, player);
        //?} else {
        /*return Optional.ofNullable(invoke(fileTeamData, file, player));
        *///?}
    }

    /** Frontier test of CONTRACTS.md section 14; deliberately never canStartTasks. */
    boolean isFrontier(Object team, Object quest) {
        return !(boolean) invoke(teamIsCompleted, team, quest)
                && (boolean) invoke(teamDependenciesComplete, team, quest)
                && (boolean) invoke(questVisible, quest, team)
                && !isExcluded(team, quest);
    }

    private boolean isExcluded(Object team, Object quest) {
        //? if >=1.21.1 {
        return (boolean) invoke(teamExcluded, team, quest);
        //?} else {
        /*return false; // FTB Quests 2100 has no exclusive questlines
        *///?}
    }

    Object completedQuest(Object questEvent) {
        return invoke(questEventQuest, questEvent);
    }

    List<ServerPlayer> onlineMembers(Object questEvent) {
        List<ServerPlayer> members = new ArrayList<>();
        for (Object member : (List<?>) invoke(progressEventOnlineMembers, questEvent)) {
            members.add((ServerPlayer) member);
        }
        return members;
    }

    /** Registers an EventActor on ObjectCompletedEvent.QUEST that always passes; returns the handle for unregister. */
    Object registerQuestCompleted(Consumer<Object> listener) {
        Object pass = invoke(eventResultPass, null);
        InvocationHandler handler = (proxy, method, args) -> switch (method.getName()) {
            case "act" -> {
                listener.accept(args[0]);
                yield pass;
            }
            case "equals" -> proxy == args[0];
            case "hashCode" -> System.identityHashCode(proxy);
            case "toString" -> "BetterLeveling quest completion listener";
            default -> throw new UnsupportedOperationException(method.getName());
        };
        Object actor = Proxy.newProxyInstance(eventActorClass.getClassLoader(), new Class<?>[] {eventActorClass}, handler);
        invoke(eventRegister, staticValue(questCompletedEvent), actor);
        return actor;
    }

    void unregisterQuestCompleted(Object actor) {
        invoke(eventUnregister, staticValue(questCompletedEvent), actor);
    }

    void registerClearFileCache(Consumer<Object> listener) {
        invoke(eventRegister, staticValue(clearFileCacheEvent), listener);
    }

    void unregisterClearFileCache(Consumer<Object> listener) {
        invoke(eventUnregister, staticValue(clearFileCacheEvent), listener);
    }

    private List<Long> dependencyIds(Object quest) {
        List<Long> ids = new ArrayList<>();
        try (Stream<?> deps = (Stream<?>) invoke(questDependencies, quest)) {
            deps.filter(questClass::isInstance).forEach(dep -> ids.add(questId(dep)));
        }
        return ids;
    }

    private static Object staticValue(Field field) {
        try {
            return field.get(null);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Object invoke(Method method, Object target, Object... args) {
        try {
            return method.invoke(target, args);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(method + " is not accessible", e);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof RuntimeException runtime) {
                throw runtime;
            }
            if (cause instanceof Error error) {
                throw error;
            }
            throw new IllegalStateException(method + " failed", cause);
        }
    }

    private static Class<?> load(ClassLoader loader, String name) throws ClassNotFoundException {
        return Class.forName(name, false, loader);
    }

    static Method method(Class<?> owner, String name, Class<?> returnType, Class<?>... params)
            throws NoSuchMethodException {
        Method method = owner.getMethod(name, params);
        if (!returnType.isAssignableFrom(method.getReturnType())) {
            throw new NoSuchMethodException(owner.getName() + "." + name + " returns " + method.getReturnType().getName()
                    + ", expected " + returnType.getName());
        }
        return method;
    }

    static Method staticMethod(Class<?> owner, String name, Class<?> returnType) throws NoSuchMethodException {
        Method method = method(owner, name, returnType);
        if (!Modifier.isStatic(method.getModifiers())) {
            throw new NoSuchMethodException(owner.getName() + "." + name + " must be static");
        }
        return method;
    }

    static Field staticField(Class<?> owner, String name, Class<?> type) throws NoSuchFieldException {
        Field field = owner.getField(name);
        if (!Modifier.isStatic(field.getModifiers()) || !type.isAssignableFrom(field.getType())) {
            throw new NoSuchFieldException(owner.getName() + "." + name + " is not a static " + type.getName());
        }
        return field;
    }
}
