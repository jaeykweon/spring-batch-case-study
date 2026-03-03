package self.exercise.springbatchcasestudy.case1.batch

import org.springframework.batch.core.Step
import org.springframework.batch.core.repository.JobRepository
import org.springframework.batch.core.step.builder.StepBuilder
import org.springframework.batch.item.ItemProcessor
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
import self.exercise.springbatchcasestudy.case1.service.AlimtalkApiService
import javax.sql.DataSource

/**
 * Step 2: 알림톡 발송 (PENDING → SUCCESS / FAILED)
 *
 * alimtalkProcessor / notificationStatusWriter 는 Step 3(재발송)과 공유한다.
 */
@Configuration
class AlimtalkSendStepConfig(
    private val jobRepository: JobRepository,
    private val transactionManager: PlatformTransactionManager,
    private val dataSource: DataSource,
    private val alimtalkApiService: AlimtalkApiService,
) {

    companion object {
        const val CHUNK_SIZE = 100
    }

    @Bean
    fun sendAlimtalkStep(): Step =
        StepBuilder("sendAlimtalkStep", jobRepository)
            .chunk<Notification, Notification>(CHUNK_SIZE, transactionManager)
            .reader(pendingNotificationReader())
            .processor(alimtalkProcessor())
            .writer(notificationStatusWriter())
            .build()

    @Bean
    fun pendingNotificationReader(): JdbcCursorItemReader<Notification> =
        JdbcCursorItemReaderBuilder<Notification>()
            .name("pendingNotificationReader")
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
    fun alimtalkProcessor(): ItemProcessor<Notification, Notification> =
        ItemProcessor { notification ->
            try {
                val response = alimtalkApiService.send(notification.phone, notification.message)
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

    @Bean
    fun notificationStatusWriter(): JdbcBatchItemWriter<Notification> =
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
