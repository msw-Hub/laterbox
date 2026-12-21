package com.laterbox.global.error;

/**
 * 하루 저장 한도 초과(429). 화면이 한도를 보여 줄 수 있게 응답에 dailyLimit을 함께 담는다(API.md 1.3절, 3.2절 7번).
 */
public class DailyLimitExceededException extends BusinessException {

    private final int dailyLimit; // 이 사용자의 하루 저장 한도

    public DailyLimitExceededException(int dailyLimit, String logMessage) {
        super(ErrorCode.DAILY_SAVE_LIMIT_EXCEEDED, logMessage);
        this.dailyLimit = dailyLimit;
    }

    public int getDailyLimit() {
        return dailyLimit;
    }
}
