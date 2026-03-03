package self.exercise.springbatchcasestudy.case1.batch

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
import javax.sql.DataSource

/**
 * Step 3: 실패 건 재발송 (FAILED → SUCCESS / FAILED)
 *
 * Processor와 Writer는 AlimtalkSendStepConfig의 Bean을 주입받아 재사용한다.
 */
@Configuration
class AlimtalkRetryStepConfig(
    private val jobRepository: JobRepository,
    private val transactionManager: PlatformTransactionManager,
    private val dataSource: DataSource,
    @Qualifier("alimtalkProcessor")
    private val alimtalkProcessor: ItemProcessor<Notification, Notification>,
    @Qualifier("notificationStatusWriter")
    private val notificationStatusWriter: JdbcBatchItemWriter<Notification>,
) {

    @Bean
    fun retryFailedAlimtalkStep(): Step =
        StepBuilder("retryFailedAlimtalkStep", jobRepository)
            .chunk<Notification, Notification>(AlimtalkSendStepConfig.CHUNK_SIZE, transactionManager)
            .reader(failedNotificationReader())
            .processor(alimtalkProcessor)
            .writer(notificationStatusWriter)
            .build()

    @Bean
    fun failedNotificationReader(): JdbcCursorItemReader<Notification> =
        JdbcCursorItemReaderBuilder<Notification>()
            .name("failedNotificationReader")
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
}
