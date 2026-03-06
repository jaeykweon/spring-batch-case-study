package self.exercise.springbatchcasestudy.case1.v2.batch

import org.springframework.batch.core.ChunkListener
import org.springframework.batch.core.Step
import org.springframework.batch.core.StepExecutionListener
import org.springframework.batch.core.repository.JobRepository
import org.springframework.batch.core.step.builder.StepBuilder
import org.springframework.batch.item.Chunk
import org.springframework.batch.item.ItemProcessor
import org.springframework.batch.item.ItemWriter
import org.springframework.batch.item.database.JdbcBatchItemWriter
import org.springframework.batch.item.database.JdbcCursorItemReader
import org.springframework.batch.item.database.builder.JdbcBatchItemWriterBuilder
import org.springframework.batch.item.database.builder.JdbcCursorItemReaderBuilder
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.jdbc.core.DataClassRowMapper
import org.springframework.transaction.PlatformTransactionManager
import self.exercise.springbatchcasestudy.case1.domain.Notification
import self.exercise.springbatchcasestudy.case1.domain.NotificationStatus
import self.exercise.springbatchcasestudy.case1.v2.service.V2AlimtalkApiService
import java.util.concurrent.CompletableFuture
import javax.sql.DataSource

/**
 * Step 2 (v2): 알림톡 발송 — CompletableFuture + Rate Limiter
 *
 * Processor는 sendAsync()를 호출하기만 한다.
 * Rate Limiter 토큰 획득과 스레드 풀 관리는 V2AlimtalkApiService가 담당한다.
 *
 * Writer에서 청크 내 모든 Future 결과를 수집해 일괄 DB 업데이트하고,
 * FailureRateMonitor에 발송 결과를 기록한다.
 * V2SendStepListener가 청크 커밋 직후 실패율을 확인해 임계치 초과 시 Job을 중단한다.
 */
@Configuration
class V2SendAlimtalkStepConfig(
    private val jobRepository: JobRepository,
    private val transactionManager: PlatformTransactionManager,
    private val dataSource: DataSource,
    private val v2AlimtalkApiService: V2AlimtalkApiService,
    private val failureRateMonitor: FailureRateMonitor,
    private val v2SendStepListener: V2SendStepListener,
) {

    companion object {
        const val CHUNK_SIZE = 100
    }

    @Bean
    fun v2SendAlimtalkStep(): Step =
        StepBuilder("v2SendAlimtalkStep", jobRepository)
            .chunk<Notification, CompletableFuture<Notification>>(CHUNK_SIZE, transactionManager)
            .reader(v2PendingNotificationReader())
            .processor(v2AlimtalkFutureProcessor())
            .writer(v2FutureResolvingWriter())
            .listener(v2SendStepListener as StepExecutionListener)
            .listener(v2SendStepListener as ChunkListener)
            .build()

    @Bean
    fun v2PendingNotificationReader(): JdbcCursorItemReader<Notification> =
        JdbcCursorItemReaderBuilder<Notification>()
            .name("v2PendingNotificationReader")
            .dataSource(dataSource)
            .sql(
                """
                SELECT id, target_id, name, phone, message, status, created_at, sent_at, error_message
                FROM notification
                WHERE status = 'PENDING'
                ORDER BY id
                """.trimIndent()
            )
            .rowMapper(DataClassRowMapper(Notification::class.java))
            .build()

    @Bean
    fun v2AlimtalkFutureProcessor(): ItemProcessor<Notification, CompletableFuture<Notification>> =
        ItemProcessor { notification ->
            v2AlimtalkApiService.sendAsync(notification.phone, notification.message)
                .thenApply { response ->
                    if (response.success) {
                        notification.copy(
                            status = NotificationStatus.SUCCESS.name,
                            sentAt = response.sentAt,
                            errorMessage = null,
                        )
                    } else {
                        notification.copy(
                            status = NotificationStatus.FAILED.name,
                            errorMessage = response.errorMessage?.take(500),
                        )
                    }
                }
                .exceptionally { e ->
                    notification.copy(
                        status = NotificationStatus.FAILED.name,
                        errorMessage = e.cause?.message?.take(500) ?: e.message?.take(500),
                    )
                }
        }

    /**
     * 청크 내 모든 Future 결과를 수집한 뒤 일괄 DB 업데이트한다.
     *
     * thenApply / exceptionally로 Future가 항상 정상 완료되므로 get()이 예외를 던지지 않는다.
     * 타임아웃 Future는 1분 후 FAILED로 완료되며, 이 시간 동안 청크 커밋이 지연된다.
     *
     * DB 업데이트 후 FailureRateMonitor에 청크 결과를 기록한다.
     * 실패율 확인은 청크 커밋 이후 afterChunk()에서 수행한다.
     */
    @Bean
    fun v2FutureResolvingWriter(): ItemWriter<CompletableFuture<Notification>> {
        val writer = v2NotificationStatusWriter()
        return ItemWriter { chunk ->
            val notifications = chunk.items.map { it.get() }
            writer.write(Chunk(notifications))
            val failed = notifications.count { it.status == NotificationStatus.FAILED.name }
            failureRateMonitor.record(total = notifications.size, failed = failed)
        }
    }

    @Bean
    fun v2NotificationStatusWriter(): JdbcBatchItemWriter<Notification> =
        JdbcBatchItemWriterBuilder<Notification>()
            .dataSource(dataSource)
            .sql(
                """
                UPDATE notification
                SET status = :status, sent_at = :sentAt, error_message = :errorMessage
                WHERE id = :id
                """.trimIndent()
            )
            .beanMapped()
            .build()
}
