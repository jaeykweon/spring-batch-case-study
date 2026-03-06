package self.exercise.springbatchcasestudy.case1.v2.batch

import org.springframework.batch.core.Job
import org.springframework.batch.core.Step
import org.springframework.batch.core.job.builder.JobBuilder
import org.springframework.batch.core.repository.JobRepository
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

/**
 * v2 Job: CompletableFuture + Rate Limiter 적용
 *
 * Step 1 (목록 생성) 은 Legacy와 동일하므로 기존 createNotificationListStep Bean을 재사용한다.
 * Step 2 (발송)     은 CompletableFuture + Rate Limiter로 교체한다.
 * Step 3 (재발송)   은 소량이므로 동기 처리하되 Rate Limiter를 준수한다.
 */
@Configuration
class V2AlimtalkJobConfig(
    private val jobRepository: JobRepository,
    @Qualifier("createNotificationListStep") private val createNotificationListStep: Step,
    @Qualifier("v2SendAlimtalkStep") private val v2SendAlimtalkStep: Step,
    @Qualifier("v2RetryFailedAlimtalkStep") private val v2RetryFailedAlimtalkStep: Step,
) {

    @Bean
    fun v2AlimtalkJob(): Job =
        JobBuilder("v2AlimtalkJob", jobRepository)
            .start(createNotificationListStep)
            .next(v2SendAlimtalkStep)
            .next(v2RetryFailedAlimtalkStep)
            .build()
}
