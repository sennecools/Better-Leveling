package com.betterleveling.mixin;

import com.betterleveling.integration.perks.HomeLimitHook;
//? if fabric {
/*import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
*///?} else {
import net.neoforged.fml.loading.LoadingModList;
import net.neoforged.fml.loading.moddiscovery.ModFileInfo;
import net.neoforged.neoforgespi.language.IModInfo;
//?}
//? if neoforge && >=1.21.9 {
/*import net.neoforged.fml.loading.FMLLoader;
*///?}
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.IMixinService;
import org.spongepowered.asm.service.MixinService;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Applies the FTB Essentials home-limit mixin only to a present, verified target; CONTRACTS.md section 10. */
public final class BetterLevelingMixinPlugin implements IMixinConfigPlugin {

    private static final Logger LOG = LoggerFactory.getLogger("betterleveling");

    @Override
    public void onLoad(String mixinPackage) {
    }

    @Override
    public String getRefMapperConfig() {
        return null;
    }

    @Override
    public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
        if (!HomesMixinGate.MIXIN_CLASS.equals(mixinClassName)) {
            return true;
        }
        try {
            Optional<String> version = ftbEssentialsVersion();
            HomesMixinGate.Decision decision = version.isEmpty()
                    ? HomesMixinGate.decide(version, false, Optional.empty())
                    : HomesMixinGate.decide(version, targetPresent(), targetMethods(), targetDescriptor());
            if (decision.apply()) {
                LOG.info(decision.reason());
            } else if (version.isPresent()) {
                LOG.warn("Better Leveling home bonus disabled: {}", decision.reason());
            }
            return decision.apply();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("Better Leveling home bonus disabled: target check failed", e);
            return false;
        }
    }

    @Override
    public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
    }

    @Override
    public List<String> getMixins() {
        return null;
    }

    @Override
    public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
    }

    @Override
    public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
        if (!HomesMixinGate.MIXIN_CLASS.equals(mixinClassName)) {
            return;
        }
        if (HomesMixinGate.injected(callsInTargetMethod(targetClass, targetDescriptor()))) {
            HomeLimitHook.markMixinApplied();
        } else {
            LOG.warn("Better Leveling home bonus disabled: {}.{} was not injected",
                    HomesMixinGate.TARGET_CLASS, HomesMixinGate.TARGET_METHOD);
        }
    }

    //? if fabric {
    /*private static Optional<String> ftbEssentialsVersion() {
        return FabricLoader.getInstance().getModContainer(HomesMixinGate.MOD_ID)
                .map(ModContainer::getMetadata)
                .map(metadata -> metadata.getVersion().getFriendlyString());
    }

    private static String targetDescriptor() {
        return HomesMixinGate.targetDescriptor(FabricLoader.getInstance().getMappingResolver()
                .mapClassName("intermediary", HomesMixinGate.SERVER_PLAYER_INTERMEDIARY));
    }
    *///?} else {
    private static Optional<String> ftbEssentialsVersion() {
        LoadingModList mods = loadingModList();
        ModFileInfo file = mods == null ? null : mods.getModFileById(HomesMixinGate.MOD_ID);
        if (file == null) {
            return Optional.empty();
        }
        return file.getMods().stream()
                .filter(mod -> HomesMixinGate.MOD_ID.equals(mod.getModId()))
                .map(IModInfo::getVersion)
                .map(Object::toString)
                .findFirst();
    }

    private static String targetDescriptor() {
        return HomesMixinGate.TARGET_DESCRIPTOR;
    }
    //?}

    //? if neoforge && >=1.21.9 {
    /*private static LoadingModList loadingModList() {
        return FMLLoader.getCurrent().getLoadingModList();
    }
    *///?}
    //? if neoforge && <1.21.9 {
    private static LoadingModList loadingModList() {
        return LoadingModList.get();
    }
    //?}

    private static boolean targetPresent() {
        try (InputStream in = MixinService.getService().getResourceAsStream(HomesMixinGate.TARGET_RESOURCE)) {
            return in != null;
        } catch (IOException e) {
            return false;
        }
    }

    private static Optional<Collection<HomesMixinGate.Method>> targetMethods() {
        IMixinService service = MixinService.getService();
        try {
            ClassNode node = service.getBytecodeProvider().getClassNode(HomesMixinGate.TARGET_CLASS);
            List<HomesMixinGate.Method> methods = new ArrayList<>();
            for (MethodNode method : node.methods) {
                methods.add(new HomesMixinGate.Method(method.name, method.desc));
            }
            return Optional.of(methods);
        } catch (ClassNotFoundException | IOException e) {
            return Optional.empty();
        }
    }

    /** Calls made by getMaxSize and by the merged handler methods it calls in the same class. */
    private static List<HomesMixinGate.Call> callsInTargetMethod(ClassNode targetClass, String targetDescriptor) {
        List<HomesMixinGate.Call> calls = new ArrayList<>();
        Optional<MethodNode> target = find(targetClass, HomesMixinGate.TARGET_METHOD, targetDescriptor);
        if (target.isEmpty()) {
            return calls;
        }
        for (MethodInsnNode call : calls(target.get())) {
            calls.add(new HomesMixinGate.Call(call.owner, call.name));
            if (call.owner.equals(targetClass.name)) {
                find(targetClass, call.name, call.desc).ifPresent(handler -> calls(handler)
                        .forEach(inner -> calls.add(new HomesMixinGate.Call(inner.owner, inner.name))));
            }
        }
        return calls;
    }

    private static Optional<MethodNode> find(ClassNode owner, String name, String descriptor) {
        return owner.methods.stream()
                .filter(method -> method.name.equals(name) && method.desc.equals(descriptor))
                .findFirst();
    }

    private static List<MethodInsnNode> calls(MethodNode method) {
        List<MethodInsnNode> calls = new ArrayList<>();
        for (AbstractInsnNode insn : method.instructions) {
            if (insn instanceof MethodInsnNode call) {
                calls.add(call);
            }
        }
        return calls;
    }
}
