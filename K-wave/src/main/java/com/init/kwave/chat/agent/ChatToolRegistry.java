package com.init.kwave.chat.agent;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** 등록된 도구 목록. Gemini 에 보낼 설명서를 만들고, 이름으로 불리면 찾아 준다 */
@Component
public class ChatToolRegistry {

    private final Map<String, ChatTool> tools = new LinkedHashMap<>();

    // 도구 빈이 하나도 없어도 뜬다 (그때는 엔진이 꺼진 것과 같다)
    @Autowired
    public ChatToolRegistry(ObjectProvider<ChatTool> tools) {
        this(tools.orderedStream().toList());
    }

    public ChatToolRegistry(List<ChatTool> tools) {
        for (ChatTool tool : tools) {
            if (!tool.name().matches("[a-zA-Z][a-zA-Z0-9_]{0,63}")) {
                throw new IllegalStateException("도구 이름 형식 오류: " + tool.name());
            }
            if (this.tools.putIfAbsent(tool.name(), tool) != null) {
                throw new IllegalStateException("도구 이름 중복: " + tool.name());
            }
        }
    }

    public Optional<ChatTool> find(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public boolean isEmpty() {
        return tools.isEmpty();
    }

    /** Gemini functionDeclarations 형식 */
    public List<Map<String, Object>> declarations() {
        return tools.values().stream()
                .map(tool -> Map.<String, Object>of(
                        "name", tool.name(),
                        "description", tool.description(),
                        "parameters", tool.parameters()))
                .toList();
    }
}
