package com.minecart.create_electronic_revolution.computer.graph;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minecart.create_electronic_revolution.CreateElectronicRevolution;
import net.minecraftforge.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 预制代码管理器：为「老旧硬盘」战利品提供按 ID 指针动态加载的预制节点图。
 * <p>
 * 物品本身不储存任何节点/连线数据，仅保存轻量 {@code ProgramId}；读取时优先从
 * {@code config/create_electronic_revolution/preset_programs/<path>.json} 加载（方便整合包自定义），
 * 若不存在则回退读取内置资源 {@code /data/<namespace>/preset_programs/<path>.json}。
 */
public final class PresetProgramManager {

    private static final Gson GSON = new Gson();
    private static final Map<String, PresetDefinition> CACHE = new ConcurrentHashMap<>();

    public static final List<String> BUILTIN_IDS = List.of(
            "create_electronic_revolution:turret_ammo_guard",
            "create_electronic_revolution:base_lockdown",
            "create_electronic_revolution:power_saver",
            "create_electronic_revolution:stress_auto_speed"
    );

    public record PresetDefinition(String id, String title, String description, NodeGraph templateGraph) {
        public NodeGraph createGraphCopy() {
            return templateGraph.copy();
        }
    }

    private PresetProgramManager() {}

    public static void clearCache() {
        CACHE.clear();
    }

    public static String normalizeId(@Nullable String rawId) {
        if (rawId == null || rawId.isBlank()) {
            return BUILTIN_IDS.get(0);
        }
        String trimmed = rawId.trim().toLowerCase();
        if (!trimmed.contains(":")) {
            trimmed = CreateElectronicRevolution.MOD_ID + ":" + trimmed;
        }
        return trimmed;
    }

    @Nullable
    public static PresetDefinition getPreset(@Nullable String rawId) {
        String id = normalizeId(rawId);
        return CACHE.computeIfAbsent(id, PresetProgramManager::loadPresetFromDiskOrJar);
    }

    @Nullable
    public static NodeGraph loadGraphCopy(@Nullable String rawId) {
        PresetDefinition def = getPreset(rawId);
        return def != null ? def.createGraphCopy() : null;
    }

    @Nullable
    private static PresetDefinition loadPresetFromDiskOrJar(String fullId) {
        int colon = fullId.indexOf(':');
        if (colon <= 0 || colon >= fullId.length() - 1) {
            return null;
        }
        String namespace = sanitizeSegment(fullId.substring(0, colon));
        String path = sanitizePath(fullId.substring(colon + 1));
        if (namespace.isEmpty() || path.isEmpty()) {
            return null;
        }

        // 1. 优先读取 config/create_electronic_revolution/preset_programs/<path>.json
        try {
            Path external = FMLPaths.CONFIGDIR.get()
                    .resolve(CreateElectronicRevolution.MOD_ID)
                    .resolve("preset_programs")
                    .resolve(path + ".json");
            if (Files.isRegularFile(external)) {
                try (Reader reader = Files.newBufferedReader(external, StandardCharsets.UTF_8)) {
                    return parsePresetJson(fullId, reader);
                }
            }
        } catch (Exception ignored) {
        }

        // 2. 回退读取内置 classpath: /data/<namespace>/preset_programs/<path>.json
        String resourcePath = "/data/" + namespace + "/preset_programs/" + path + ".json";
        try (InputStream is = PresetProgramManager.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                try (Reader reader = new InputStreamReader(is, StandardCharsets.UTF_8)) {
                    return parsePresetJson(fullId, reader);
                }
            }
        } catch (Exception ignored) {
        }

        return null;
    }

    private static PresetDefinition parsePresetJson(String fullId, Reader reader) {
        JsonObject root = GSON.fromJson(reader, JsonObject.class);
        if (root == null) {
            return null;
        }
        String title = root.has("title") ? root.get("title").getAsString() : fullId;
        String desc = root.has("description") ? root.get("description").getAsString() : "";

        NodeGraph graph = new NodeGraph();

        if (root.has("variables") && root.get("variables").isJsonObject()) {
            JsonObject vars = root.getAsJsonObject("variables");
            for (Map.Entry<String, JsonElement> entry : vars.entrySet()) {
                if (entry.getValue().isJsonPrimitive() && entry.getValue().getAsJsonPrimitive().isNumber()) {
                    graph.setVariable(entry.getKey(), entry.getValue().getAsDouble());
                }
            }
        }

        Map<Integer, Integer> idRemap = new java.util.HashMap<>();
        if (root.has("nodes") && root.get("nodes").isJsonArray()) {
            JsonArray nodes = root.getAsJsonArray("nodes");
            for (JsonElement el : nodes) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                String typeId = obj.has("type") ? obj.get("type").getAsString() : "constant";
                NodeType type = NodeType.byId(typeId);
                if (type == null) continue;
                int x = obj.has("x") ? obj.get("x").getAsInt() : 40;
                int y = obj.has("y") ? obj.get("y").getAsInt() : 40;
                GraphNode node = graph.addNode(type, x, y);
                if (obj.has("id")) {
                    idRemap.put(obj.get("id").getAsInt(), node.id);
                }
                if (obj.has("paramA")) node.paramA = obj.get("paramA").getAsDouble();
                if (obj.has("paramB")) node.paramB = obj.get("paramB").getAsDouble();
                if (obj.has("textParam")) node.textParam = obj.get("textParam").getAsString();
                if (obj.has("itemParamA")) node.itemParamA = obj.get("itemParamA").getAsString();
                if (obj.has("itemParamB")) node.itemParamB = obj.get("itemParamB").getAsString();
            }
        }

        if (root.has("wires") && root.get("wires").isJsonArray()) {
            JsonArray wires = root.getAsJsonArray("wires");
            for (JsonElement el : wires) {
                if (!el.isJsonObject()) continue;
                JsonObject obj = el.getAsJsonObject();
                int from = idRemap.getOrDefault(obj.get("from").getAsInt(), obj.get("from").getAsInt());
                int fromPin = obj.has("fromPin") ? obj.get("fromPin").getAsInt() : 0;
                int to = idRemap.getOrDefault(obj.get("to").getAsInt(), obj.get("to").getAsInt());
                int toPin = obj.has("toPin") ? obj.get("toPin").getAsInt() : 0;
                graph.connect(from, fromPin, to, toPin);
            }
        }

        graph.getProjectTree().snapshotActiveFrom(graph);
        return new PresetDefinition(fullId, title, desc, graph);
    }

    private static String sanitizeSegment(String s) {
        return s.replaceAll("[^a-z0-9_\\-]", "");
    }

    private static String sanitizePath(String s) {
        String clean = s.replace('\\', '/').replaceAll("[^a-z0-9_\\-/]", "");
        while (clean.contains("..")) {
            clean = clean.replace("..", "");
        }
        while (clean.startsWith("/")) {
            clean = clean.substring(1);
        }
        return clean;
    }
}
