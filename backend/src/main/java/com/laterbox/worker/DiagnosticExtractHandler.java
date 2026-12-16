package com.laterbox.worker;

// Task 055: 실제 EXTRACT 처리기(ExtractJobHandler)가 생겨 종류마다 처리기 하나 규칙에 따라 클래스 전체를 주석 처리했다.
// 강제 종료 확인은 다시 필요하면 주석을 풀되, ExtractJobHandler와 동시에 켜지 않는다.

// import com.laterbox.job.domain.enums.JobType;
// import com.laterbox.job.dto.ClaimedJob;
// import com.laterbox.job.service.JobHandler;
// import com.laterbox.job.service.ResultWriter;
// import lombok.extern.slf4j.Slf4j;
// import org.springframework.beans.factory.annotation.Value;
// import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
// import org.springframework.jdbc.core.simple.JdbcClient;
// import org.springframework.stereotype.Component;
//
// import java.time.Duration;
//
// /**
//  * 강제 종료 복구 확인용 수집 처리기(Task 042, 개발자 결정 2026-12-16). 외부 요청 없이 정한 시간만큼 기다렸다가 끝난다.
//  * 실제 본문 수집 처리기(Task 055)가 없을 때 "처리 중" 상태를 만들어 서버를 죽여 보려고 둔다.
//  * 기본은 꺼져 있고 개발 PC 확인용 Compose 파일(infra/docker-compose.killtest.yml)에서만 켠다.
//  * Task 055에서 실제 처리기가 생기면 종류마다 처리기가 하나여야 하므로 이 클래스는 주석 처리한다.
//  */
// @Slf4j
// @Component
// @ConditionalOnProperty(name = "laterbox.worker.diagnostic-handler.enabled", havingValue = "true")
// public class DiagnosticExtractHandler implements JobHandler {
//
//     private final JdbcClient jdbcClient;
//     private final Duration delay; // 처리에 걸리는 척하는 시간
//
//     public DiagnosticExtractHandler(JdbcClient jdbcClient,
//                                     @Value("${laterbox.worker.diagnostic-handler.delay:40s}") Duration delay) {
//         this.jdbcClient = jdbcClient;
//         this.delay = delay;
//         log.warn("확인용 수집 처리기가 켜져 있다. 운영에서는 켜지 않는다: delay={}", delay);
//     }
//
//     @Override
//     public JobType jobType() {
//         return JobType.EXTRACT;
//     }
//
//     @Override
//     public ResultWriter handle(ClaimedJob job) {
//         // 1. 처리하는 척 기다린다. 이 사이에 서버를 강제 종료한다
//         log.info("확인용 처리 시작: jobId={}, attempt={}, delay={}", job.id(), job.attemptCount(), delay);
//         try {
//             Thread.sleep(delay.toMillis());
//         } catch (InterruptedException e) {
//             Thread.currentThread().interrupt();
//             throw new IllegalStateException("확인용 처리 중단", e);
//         }
//
//         // 2. 결과로 제목만 남기고 수집 완료로 바꾼다(요약 작업은 만들지 않는다)
//         return new ResultWriter() {
//             @Override
//             public void write(Long articleId) {
//                 jdbcClient.sql("""
//                                 UPDATE articles SET title = 'diagnostic-done', extract_status = 'COMPLETED',
//                                                     summary_status = 'PENDING', updated_at = now()
//                                  WHERE id = :id
//                                 """)
//                         .param("id", articleId)
//                         .update();
//             }
//         };
//     }
// }
