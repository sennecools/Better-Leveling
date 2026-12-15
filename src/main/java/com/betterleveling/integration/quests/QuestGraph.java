package com.betterleveling.integration.quests;

import com.betterleveling.core.daily.QuestRef;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** Immutable snapshot of the FTB quest dependency graph in chapter then quest order (CONTRACTS.md section 14). */
final class QuestGraph {

    private static final Pattern FORMATTING = Pattern.compile("[&§][0-9a-fk-orA-FK-OR]");

    record Node(long id, String code, String title, List<Long> dependencies, Object handle) {
        Node {
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(title, "title");
            dependencies = List.copyOf(dependencies);
            Objects.requireNonNull(handle, "handle");
        }
    }

    private final List<Node> ordered;
    private final Map<Long, Integer> depths;

    private QuestGraph(List<Node> ordered, Map<Long, Integer> depths) {
        this.ordered = ordered;
        this.depths = depths;
    }

    /** Duplicate ids keep their first occurrence; dependencies on unknown ids and cycle back-edges are ignored. */
    static QuestGraph build(List<Node> nodes) {
        Map<Long, Node> byId = new LinkedHashMap<>();
        for (Node node : nodes) {
            byId.putIfAbsent(node.id(), node);
        }
        return new QuestGraph(List.copyOf(byId.values()), Collections.unmodifiableMap(depths(byId)));
    }

    static int tierForDepth(int depth) {
        if (depth < 0) {
            throw new IllegalArgumentException("depth must be >= 0: " + depth);
        }
        if (depth <= 1) {
            return 1;
        }
        if (depth <= 3) {
            return 2;
        }
        if (depth <= 6) {
            return 3;
        }
        return depth <= 10 ? 4 : 5;
    }

    /** Strips legacy formatting codes; blank titles read as the quest code. */
    static String plainTitle(String raw, String code) {
        String plain = raw == null ? "" : FORMATTING.matcher(raw).replaceAll("").strip();
        return plain.isEmpty() ? code : plain;
    }

    List<Node> ordered() {
        return ordered;
    }

    OptionalInt depth(long id) {
        Integer depth = depths.get(id);
        return depth == null ? OptionalInt.empty() : OptionalInt.of(depth);
    }

    OptionalInt tier(long id) {
        OptionalInt depth = depth(id);
        return depth.isPresent() ? OptionalInt.of(tierForDepth(depth.getAsInt())) : OptionalInt.empty();
    }

    /** Nodes whose handle passes {@code open}, in graph order. */
    List<QuestRef> frontier(Predicate<Object> open) {
        List<QuestRef> refs = new ArrayList<>();
        for (Node node : ordered) {
            if (open.test(node.handle())) {
                refs.add(new QuestRef(node.code(), node.title(), tierForDepth(depths.get(node.id()))));
            }
        }
        return List.copyOf(refs);
    }

    private static Map<Long, Integer> depths(Map<Long, Node> byId) {
        Map<Long, Integer> depths = new HashMap<>();
        Set<Long> onStack = new HashSet<>();
        Deque<Frame> stack = new ArrayDeque<>();
        for (Node root : byId.values()) {
            if (depths.containsKey(root.id())) {
                continue;
            }
            stack.push(new Frame(root));
            onStack.add(root.id());
            while (!stack.isEmpty()) {
                Frame top = stack.peek();
                if (top.pending.hasNext()) {
                    Node dep = byId.get(top.pending.next());
                    if (dep != null && !depths.containsKey(dep.id()) && onStack.add(dep.id())) {
                        stack.push(new Frame(dep));
                    }
                    continue;
                }
                int depth = 0;
                for (Long dep : top.node.dependencies()) {
                    Integer known = depths.get(dep);
                    if (known != null) {
                        depth = Math.max(depth, known + 1);
                    }
                }
                depths.put(top.node.id(), depth);
                onStack.remove(top.node.id());
                stack.pop();
            }
        }
        return depths;
    }

    private static final class Frame {
        final Node node;
        final Iterator<Long> pending;

        Frame(Node node) {
            this.node = node;
            this.pending = node.dependencies().iterator();
        }
    }
}
