package self.exercise.springbatchcasestudy.case1.v2.batch

import org.springframework.batch.core.Step
import org.springframework.batch.core.repository.JobRepository
import org.springframework.batch.core.step.builder.StepBuilder
import org.springframework.batch.item.ItemProcessor
import org.springframework.batch.item.database.JdbcBatchItemWriter
import org.springframework.batch.item.database.JdbcCursorItemReader
import org.springframework.batch.item.database.builder.JdbcCursorItemReaderBuilder
import org.springframework.beans.factory.annotation.Qualifier
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.DataClassRowMapper
import org.springframework.transaction.PlatformTransactionManager
import self.exercise.springbatchcasestudy.case1.domain.Notification
import self.exercise.springbatchcasestudy.case1.domain.NotificationStatus
import self.exercise.springbatchcasestudy.case1.v2.service.V2AlimtalkApiService
import javax.sql.DataSource

/**
 * Step 3 (v2): 실패 건 재발송 (FAILED → SUCCESS / FAILED)
 *
 * 실패 건은 전체의 0.01% 수준으로 소량이므로 CompletableFuture 없이 동기 처리한다.
 * acquireToken()으로 Rate Limiter를 준수하며, Writer는 발송 Step과 공유한다.
 */
@Configuration
class V2AlimtalkRetryStepConfig(
    private val jobRepository: JobRepository,
    private val transactionManager: PlatformTransactionManager,
    private val dataSource: DataSource,
    private val v2AlimtalkApiService: V2AlimtalkApiService,
    @Qualifier("v2NotificationStatusWriter")
    private val v2NotificationStatusWriter: JdbcBatchItemWriter<Notification>,
) {

    @Bean
    fun v2RetryFailedAlimtalkStep(): Step =
        StepBuilder("v2RetryFailedAlimtalkStep", jobRepository)
            .chunk<Notification, Notification>(V2SendAlimtalkStepConfig.CHUNK_SIZE, transactionManager)
            .reader(v2FailedNotificationReader())
            .processor(v2RetryAlimtalkProcessor())
            .writer(v2NotificationStatusWriter)
            .build()

    @Bean
    fun v2FailedNotificationReader(): JdbcCursorItemReader<Notification> =
        JdbcCursorItemReaderBuilder<Notification>()
            .name("v2FailedNotificationReader")
            .dataSource(dataSource)
            .sql(
                """
                SELECT id, target_id, name, phone, message, status, created_at, sent_at, error_message
                FROM notification
                WHERE status = 'FAILED'
                ORDER BY id
                """.trimIndent()
            )
            .rowMapper(DataClassRowMapper(Notification::class.java))
            .build()

    /**
     * Notification은 val 필드만 가진 data class이므로 필드를 직접 수정할 수 없다.
     * copy()는 변경할 필드만 지정하고 나머지는 원본 값을 그대로 유지한 새 인스턴스를 반환하는
     * Kotlin data class의 관용적 방법이다.
     */
    @Bean
    fun v2RetryAlimtalkProcessor(): ItemProcessor<Notification, Notification> =
        ItemProcessor { notification ->
            try {
                val response = v2AlimtalkApiService.send(notification.phone, notification.message)
                notification.copy(
                    status = NotificationStatus.SUCCESS.name,
                    sentAt = response.sentAt,
                    errorMessage = null,
                )
            } catch (e: Exception) {
                notification.copy(
                    status = NotificationStatus.FAILED.name,
                    errorMessage = e.message?.take(500),
                )
            }
        }
}
