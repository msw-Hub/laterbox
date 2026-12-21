package com.laterbox.job.service;

import com.laterbox.job.domain.enums.JobType;
import com.laterbox.job.dto.ClaimedJob;

/**
 * 작업 한 종류를 실제로 처리하는 일(본문 수집은 Task 055, AI 요약은 5단계). 워커가 트랜잭션 밖에서 부른다.
 * 외부 요청·AI 호출은 handle 안에서 하고, DB에 쓸 결과는 돌려준 ResultWriter가 결과 반영 트랜잭션 안에서 쓴다.
 */
public interface JobHandler {

    /** 이 처리기가 맡는 작업 종류. 종류마다 처리기는 하나다. */
    JobType jobType();

    /** 작업을 처리하고 결과를 쓸 함수를 돌려준다. 예상할 수 있는 실패는 JobFailedException으로 알린다. */
    ResultWriter handle(ClaimedJob job);
}
