package com.init.kwave.chat.agent;

/** 모델 호출 실패. 어떤 경우든 엔진은 기존 챗봇으로 돌아가고, reason 만 로그에 남긴다 */
public class AgentModelException extends Exception {

    public enum Reason {
        /** 402 선불 크레딧 잔액 없음 */
        NO_CREDIT,
        /** 429 한도 초과 */
        RATE_LIMITED,
        /** 응답 시간 초과 */
        TIMEOUT,
        /** 503 등 일시 장애 */
        UNAVAILABLE,
        /** 그 밖의 오류 (잘못된 요청, 응답 형식 등) */
        ERROR
    }

    private final Reason reason;

    public AgentModelException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public AgentModelException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
