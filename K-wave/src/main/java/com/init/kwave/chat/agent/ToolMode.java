package com.init.kwave.chat.agent;

/** 이번 호출에서 도구를 어떻게 쓰게 할지 (Gemini functionCallingConfig.mode) */
public enum ToolMode {
    /** 모델이 정함 */
    AUTO,
    /** 반드시 도구를 하나 이상 부름 (이어지는 질문의 첫 왕복: 앞 대화 글만 보고 답하지 않고 다시 찾게) */
    ANY,
    /** 도구를 더 부르지 못함 (왕복 한도의 마지막 호출) */
    NONE
}
