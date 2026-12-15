package com.init.kwave.chat.agent.tool;

import com.fasterxml.jackson.databind.JsonNode;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** 도구 받는 값 읽기·설명서 만들기 도우미. 값이 잘못되면 IllegalArgumentException (모델에 오류로 돌려줌) */
final class ToolArgs {

    private ToolArgs() {
    }

    static Integer requiredInt(JsonNode args, String name) {
        Integer value = optionalInt(args, name);
        if (value == null) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }

    static Integer optionalInt(JsonNode args, String name) {
        JsonNode node = args.path(name);
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        if (node.isNumber() && node.canConvertToInt()) {
            return node.intValue();
        }
        if (node.isTextual() && node.asText().strip().matches("-?\\d{1,9}")) {
            return Integer.parseInt(node.asText().strip());
        }
        throw new IllegalArgumentException(name + " must be an integer");
    }

    static String requiredText(JsonNode args, String name) {
        String value = optionalText(args, name);
        if (value == null) {
            throw new IllegalArgumentException(name + " is required");
        }
        return value;
    }

    static String optionalText(JsonNode args, String name) {
        JsonNode node = args.path(name);
        if (node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText().strip();
        if (value.isEmpty()) {
            return null;
        }
        if (value.length() > 200) {
            throw new IllegalArgumentException(name + " is too long");
        }
        return value;
    }

    static Boolean optionalBool(JsonNode args, String name) {
        JsonNode node = args.path(name);
        if (node.isBoolean()) {
            return node.booleanValue();
        }
        if (node.isTextual() && List.of("true", "false").contains(node.asText().toLowerCase())) {
            return Boolean.parseBoolean(node.asText());
        }
        return null;
    }

    static String optionalEnum(JsonNode args, String name, List<String> allowed) {
        String value = optionalText(args, name);
        if (value == null) {
            return null;
        }
        return allowed.stream().filter(a -> a.equalsIgnoreCase(value)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException(name + " must be one of " + allowed));
    }

    // 여러 값 (배열, 또는 쉼표로 이은 글자). 허용 값이 아니면 오류. 없으면 빈 목록
    static List<String> optionalEnumList(JsonNode args, String name, List<String> allowed) {
        JsonNode node = args.path(name);
        List<String> values = new java.util.ArrayList<>();
        if (node.isArray()) {
            node.forEach(item -> values.add(item.asText()));
        } else if (node.isTextual()) {
            values.addAll(List.of(node.asText().split(",")));
        }
        List<String> result = new java.util.ArrayList<>();
        for (String raw : values) {
            String value = raw.strip();
            if (value.isEmpty()) {
                continue;
            }
            String matched = allowed.stream().filter(a -> a.equalsIgnoreCase(value)).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException(name + " must be from " + allowed));
            if (!result.contains(matched)) {
                result.add(matched);
            }
        }
        return result;
    }

    // ── 설명서 (JSON Schema) ──

    static Map<String, Object> object(Map<String, Object> properties, String... required) {
        Map<String, Object> schema = new LinkedHashMap<>();
        schema.put("type", "object");
        schema.put("properties", properties);
        if (required.length > 0) {
            schema.put("required", List.of(required));
        }
        return schema;
    }

    static Map<String, Object> integer(String description) {
        return Map.of("type", "integer", "description", description);
    }

    static Map<String, Object> string(String description) {
        return Map.of("type", "string", "description", description);
    }

    static Map<String, Object> bool(String description) {
        return Map.of("type", "boolean", "description", description);
    }

    static Map<String, Object> enumOf(String description, List<String> values) {
        return Map.of("type", "string", "description", description, "enum", values);
    }

    static Map<String, Object> enumArray(String description, List<String> values) {
        return Map.of("type", "array", "description", description, "items", Map.of("type", "string", "enum", values));
    }
}
