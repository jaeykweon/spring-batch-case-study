package self.exercise.springbatchcasestudy.case1.batch

import org.springframework.batch.core.Job
import org.springframework.batch.core.Step
import org.springframework.batch.core.job.builder.JobBuilder
import org.springframework.batch.core.repository.JobRepository
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * Stage 1: 기본 단일 스레드 청크 처리
 *
 * 처리 흐름:
 *   Step 1 (목록 생성):  notification_target READ → Notification(PENDING) 생성 → notification INSERT
 *   Step 2 (알림톡 발송): notification(PENDING) READ → 외부 API 호출 → notification UPDATE
 *   Step 3 (실패 재발송): notification(FAILED)  READ → 외부 API 재호출 → notification UPDATE
 */
@Configuration
class AlimtalkJobConfig(
    private val jobRepository: JobRepository,
    @Qualifier("createNotificationListStep") private val createNotificationListStep: Step,
    @Qualifier("sendAlimtalkStep") private val sendAlimtalkStep: Step,
    @Qualifier("retryFailedAlimtalkStep") private val retryFailedAlimtalkStep: Step,
) {

    @Bean
    fun alimtalkJob(): Job =
        JobBuilder("alimtalkJob", jobRepository)
            .start(createNotificationListStep)
            .next(sendAlimtalkStep)
            .next(retryFailedAlimtalkStep)
            .build()
}
